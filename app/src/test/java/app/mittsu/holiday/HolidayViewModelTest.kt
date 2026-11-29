package app.mittsu.holiday

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mittsu.dashboard.DashboardViewModel
import app.mittsu.database.MittsuDatabase
import app.mittsu.domain.model.ReviewManagementMode
import app.mittsu.network.FakeWaniKani
import app.mittsu.quiz.FakeSettings
import app.mittsu.repository.MemoryTokenStore
import app.mittsu.repository.SampleDashboardRepository
import app.mittsu.repository.WaniKaniAccountRepository
import app.mittsu.reviews.ReviewRepository
import app.mittsu.reviews.ReviewSubmitter
import app.mittsu.reviews.ReviewTestData
import app.mittsu.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HolidayViewModelTest {
    private lateinit var fake: FakeWaniKani
    private lateinit var db: MittsuDatabase
    private lateinit var account: WaniKaniAccountRepository
    private lateinit var repo: ReviewRepository
    private lateinit var scope: CoroutineScope
    private val now = Instant.parse("2026-11-28T12:00:00Z")
    private val today = LocalDate.of(2026, 11, 28)

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        fake = FakeWaniKani().start()
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), MittsuDatabase::class.java)
            .allowMainThreadQueries().build()
        val tokens = MemoryTokenStore()
        val client = fake.client(tokens::get)
        account = WaniKaniAccountRepository(tokens, client, db)
        runBlocking { account.connect(fake.validToken) }
        // 3 due now, and the seed's other assignments.
        runBlocking { ReviewTestData.seed(db, due = 3, dueAt = now.minusSeconds(3600).toEpochMilli()) }
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        repo = ReviewRepository(db, ReviewSubmitter(client, db, clock), { }, clock, scope)
    }

    @After fun tearDown() { scope.cancel(); Dispatchers.resetMain(); db.close(); fake.shutdown() }

    private fun vm(settings: FakeSettings) =
        HolidayViewModel(settings, account, repo, clock = { now.toEpochMilli() }, zone = ZoneOffset.UTC)

    private fun <T> HolidayViewModel.awaitState(test: (HolidayUiState) -> T?): T = runBlocking {
        val collector = scope.launch { state.collect {} }
        try {
            withTimeout(10_000) {
                var result: T? = null
                while (result == null) { result = test(state.value); if (result == null) delay(10) }
                result
            }
        } finally { collector.cancel() }
    }

    private fun awaitHoliday(settings: FakeSettings, test: (HolidayPlan?) -> Boolean) = runBlocking {
        withTimeout(10_000) { while (!test(settings.settings.value.holiday)) delay(10) }
    }

    @Test fun savesADraftAndForecastsTheReturn() {
        val settings = FakeSettings()
        val vm = vm(settings)
        val collector = scope.launch { vm.state.collect {} }
        vm.onOpen()
        assertFalse(vm.awaitState { it.takeIf { s -> s.connected } }.canSave)
        vm.setDates(today.plusDays(7), today.plusDays(2)) // reversed on purpose
        vm.setKeepWarm(10)
        vm.setEaseBackIn(false)
        val s = vm.awaitState { it.takeIf { s -> (s.reviewsWaitingOnReturn ?: 0) >= 3 && s.draft.keepWarm == 10 } }
        assertEquals(today.plusDays(2), s.draft.start)
        assertEquals(today.plusDays(7), s.draft.end)
        assertTrue(s.lessonWarning) // leaving in 2 days
        assertTrue(s.reviewsWaitingOnReturn!! >= 3)
        assertTrue(s.canSave)
        vm.save()
        awaitHoliday(settings) { it != null }
        val saved = settings.settings.value.holiday!!
        assertEquals(HolidayPlan.of(today.plusDays(2), today.plusDays(7), 10, easeBackIn = false), saved)
        assertEquals(HolidayStatus.Planned(2), vm.awaitState { it.status })
        collector.cancel()
    }

    @Test fun backEarlyEndsTheHolidayYesterday() {
        val settings = FakeSettings(AppSettings(holiday = HolidayPlan.of(today.minusDays(3), today.plusDays(4))))
        val vm = vm(settings)
        val collector = scope.launch { vm.state.collect {} }
        vm.awaitState { it.status as? HolidayStatus.Away }
        vm.endNow()
        awaitHoliday(settings) { it?.end == today.minusDays(1).toString() }
        assertEquals(HolidayStatus.Back(1), vm.awaitState { it.status as? HolidayStatus.Back })
        collector.cancel()
    }

    @Test fun endingOrCancellingAHolidayThatHasNotStartedRemovesIt() {
        val settings = FakeSettings(AppSettings(holiday = HolidayPlan.of(today.plusDays(5), today.plusDays(9))))
        val vm = vm(settings)
        val collector = scope.launch { vm.state.collect {} }
        vm.awaitState { it.saved }
        vm.cancel()
        awaitHoliday(settings) { it == null }
        collector.cancel()
    }

    @Test fun vacationModeIsReportedOnlyAsWaniKaniGivesIt() {
        val vm = vm(FakeSettings())
        val s = vm.awaitState { it.takeIf { s -> s.connected } }
        assertNull("the fixture user has current_vacation_started_at = null", s.vacationSince)
    }

    @Test fun dashboardSwitchesToGentleRecoveryOnceOnReturn() {
        val plan = HolidayPlan.of(today.minusDays(10), today.minusDays(1), easeBackIn = true)
        val settings = FakeSettings(AppSettings(reviewMode = ReviewManagementMode.DAILY_BALANCE, holiday = plan))
        DashboardViewModel(SampleDashboardRepository(), settings, today = { today })
        runBlocking { withTimeout(10_000) { while (settings.settings.value.holiday?.returnHandled != true) delay(10) } }
        assertEquals(ReviewManagementMode.GENTLE_RECOVERY, settings.settings.value.reviewMode)

        // Switched back by hand: a second open doesn't switch again.
        runBlocking { settings.setReviewMode(ReviewManagementMode.STANDARD) }
        DashboardViewModel(SampleDashboardRepository(), settings, today = { today })
        runBlocking { delay(200) }
        assertEquals(ReviewManagementMode.STANDARD, settings.settings.value.reviewMode)
    }

    @Test fun dashboardLeavesTheModeAloneWithoutEaseBackInAndClearsOldPlans() {
        val settings = FakeSettings(AppSettings(holiday = HolidayPlan.of(today.minusDays(10), today.minusDays(1), easeBackIn = false)))
        DashboardViewModel(SampleDashboardRepository(), settings, today = { today })
        runBlocking { withTimeout(10_000) { while (settings.settings.value.holiday?.returnHandled != true) delay(10) } }
        assertEquals(ReviewManagementMode.DAILY_BALANCE, settings.settings.value.reviewMode)

        val old = FakeSettings(AppSettings(holiday = HolidayPlan.of(today.minusDays(20), today.minusDays(9))))
        DashboardViewModel(SampleDashboardRepository(), old, today = { today })
        runBlocking { withTimeout(10_000) { while (old.settings.value.holiday != null) delay(10) } }
        assertNotNull(old.settings.value)
    }
}
