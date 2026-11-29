package app.mittsu.repository

import app.mittsu.database.MittsuDatabase
import app.mittsu.database.ReviewStatus
import app.mittsu.domain.model.ConnectionState
import app.mittsu.domain.model.DashboardSummary
import app.mittsu.domain.model.ReviewManagementMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.ZoneId
import java.time.LocalDate
import app.mittsu.domain.model.DayCount

/**
 * Shows the real account once connected, and clearly labelled sample data before that.
 * Numbers are recomputed every minute so "due now" stays accurate as reviews become available.
 */
class AccountDashboardRepository(
    private val account: AccountRepository,
    private val db: MittsuDatabase,
    private val sample: DashboardRepository,
    private val clock: Clock = Clock.systemUTC(),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : DashboardRepository {

    private val ticker = flow {
        while (true) {
            emit(clock.instant())
            delay(60_000)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun summary(): Flow<DashboardSummary> = account.connection.flatMapLatest { state ->
        when (state) {
            ConnectionState.Disconnected -> sample.summary()
            is ConnectionState.Connected -> combine(
                combine(db.users().observe().filterNotNull(), db.assignments().observeVisible(), db.reviewStatistics().observeVisible(), ::Triple),
                db.pendingReviews().observeSince(clock.millis() - Duration.ofDays(2).toMillis()),
                db.dailyLog().observeFrom(LocalDate.now(clock.withZone(zone())).minusDays(HISTORY_DAYS).toString()),
                ticker,
            ) { (user, assignments, stats), finished, log, now ->
                val today = now.atZone(zone()).toLocalDate()
                val history = log.mapNotNull { row ->
                    runCatching { DayCount(LocalDate.parse(row.date), row.reviews, row.lessons) }.getOrNull()
                }
                // WaniKani's API no longer lists past reviews, so "today" counts reviews done in Mittsu.
                val completedToday = history.firstOrNull { it.date == today }?.reviews ?: 0
                // Reviews finished here but not yet sent are no longer due from the user's point of view.
                val waiting = finished.filter { it.status == ReviewStatus.PENDING }.map { it.assignmentId }.toSet()
                // Target and mode are overlaid from settings by the ViewModel.
                DashboardCalculator.summarise(
                    user, assignments.filterNot { it.id in waiting }, stats, now, 50, ReviewManagementMode.DAILY_BALANCE,
                    reviewsCompletedToday = completedToday,
                ).copy(history = history)
            }
        }
    }

    private companion object { const val HISTORY_DAYS = 60L }

    override suspend fun refresh() {
        if (account.isConnected) account.sync(force = true) else sample.refresh()
    }
}
