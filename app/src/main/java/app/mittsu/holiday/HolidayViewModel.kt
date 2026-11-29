package app.mittsu.holiday

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mittsu.AppContainer
import app.mittsu.domain.model.ConnectionState
import app.mittsu.domain.model.SyncStatus
import app.mittsu.repository.AccountRepository
import app.mittsu.repository.DashboardCalculator
import app.mittsu.reviews.ReviewRepository
import app.mittsu.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** What the user is editing before saving. Starts from the saved plan, if any. */
data class HolidayDraft(
    val start: LocalDate? = null,
    val end: LocalDate? = null,
    val keepWarm: Int = 0,
    val easeBackIn: Boolean = true,
)

data class HolidayUiState(
    val today: LocalDate = LocalDate.now(),
    val connected: Boolean = false,
    val saved: HolidayPlan? = null,
    val status: HolidayStatus? = null,
    val draft: HolidayDraft = HolidayDraft(),
    /** Reviews already scheduled to come due by the end of the (draft) holiday. */
    val reviewsWaitingOnReturn: Int? = null,
    /** The draft starts within a few days: lessons now would come back as reviews while away. */
    val lessonWarning: Boolean = false,
    /** WaniKani's account says Vacation Mode is on, since this time. Null = off, or unknown. */
    val vacationSince: Instant? = null,
    val checking: Boolean = false,
    val lastChecked: Instant? = null,
    val checkFailed: String? = null,
) {
    val canSave: Boolean get() = draft.start != null && draft.end != null && !draft.end.isBefore(draft.start) && !draft.end.isBefore(today)
}

/**
 * Holiday Mode. Planning a holiday here changes only Mittsu's suggestions. The only thing that
 * pauses WaniKani is its own Vacation Mode, which can be turned on only on WaniKani's website;
 * this screen links there and reports its state exactly as WaniKani's account data gives it.
 */
class HolidayViewModel(
    private val settings: SettingsRepository,
    private val account: AccountRepository,
    private val reviews: ReviewRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private val draft = MutableStateFlow<HolidayDraft?>(null)
    private val schedule = MutableStateFlow<List<Long>>(emptyList())

    private fun today() = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    val state: StateFlow<HolidayUiState> = combine(
        settings.settings, draft, schedule, account.connection, account.syncStatus,
    ) { s, d, sched, connection, sync ->
        val today = today()
        val saved = s.holiday
        val current = d ?: saved?.let { HolidayDraft(it.startDate, it.endDate, it.keepWarm, it.easeBackIn) } ?: HolidayDraft()
        val user = (connection as? ConnectionState.Connected)?.user
        val endExclusive = current.end?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()
        HolidayUiState(
            today = today,
            connected = connection is ConnectionState.Connected,
            saved = saved,
            status = saved?.status(today),
            draft = current,
            reviewsWaitingOnReturn = endExclusive?.takeIf { connection is ConnectionState.Connected }?.let { HolidayForecast.reviewsDueBy(sched, it) },
            lessonWarning = current.start?.let { !it.isBefore(today) && it <= today.plusDays(HolidayForecast.LESSON_CUTOFF_DAYS.toLong()) } == true,
            vacationSince = user?.vacationStartedAt,
            checking = sync is SyncStatus.Running,
            lastChecked = (sync as? SyncStatus.Done)?.at,
            checkFailed = (sync as? SyncStatus.Failed)?.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HolidayUiState())

    fun onOpen() {
        viewModelScope.launch {
            schedule.value = reviews.assignments()
                .filter { DashboardCalculator.isInReview(it) && it.availableAt != null }
                .map { it.availableAt!! }
        }
    }

    private fun edit(change: (HolidayDraft) -> HolidayDraft) { draft.value = change(state.value.draft) }

    fun setDates(start: LocalDate, end: LocalDate) = edit { it.copy(start = minOf(start, end), end = maxOf(start, end)) }
    fun setKeepWarm(amount: Int) = edit { it.copy(keepWarm = amount) }
    fun setEaseBackIn(on: Boolean) = edit { it.copy(easeBackIn = on) }

    fun save() {
        val d = state.value.draft
        if (!state.value.canSave) return
        viewModelScope.launch {
            settings.setHoliday(HolidayPlan.of(d.start!!, d.end!!, d.keepWarm, d.easeBackIn))
            draft.value = null
        }
    }

    /** Back early: the holiday ends yesterday, so today counts as the first day back. */
    fun endNow() {
        val plan = state.value.saved ?: return
        viewModelScope.launch {
            val today = today()
            if (plan.startDate >= today) settings.setHoliday(null)
            else settings.setHoliday(plan.copy(end = today.minusDays(1).toString()))
            draft.value = null
        }
    }

    fun cancel() {
        viewModelScope.launch { settings.setHoliday(null); draft.value = null }
    }

    /** Re-reads the account from WaniKani, so Vacation Mode is shown as WaniKani has it now. */
    fun checkVacationMode() {
        if (!account.isConnected) return
        viewModelScope.launch { account.sync(force = true) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { HolidayViewModel(container.settingsRepository, container.accountRepository, container.reviewRepository) }
        }
    }
}
