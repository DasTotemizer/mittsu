package app.mittsu.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mittsu.AppContainer
import app.mittsu.domain.model.DashboardSummary
import app.mittsu.domain.model.ReviewPlan
import app.mittsu.domain.model.SyncStatus
import app.mittsu.repository.AccountRepository
import app.mittsu.repository.DashboardRepository
import app.mittsu.settings.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Ready(val summary: DashboardSummary, val sync: SyncStatus = SyncStatus.Idle) : DashboardUiState
}

class DashboardViewModel(
    private val repository: DashboardRepository,
    private val settingsRepository: SettingsRepository,
    private val account: AccountRepository? = null,
    private val today: () -> java.time.LocalDate = java.time.LocalDate::now,
) : ViewModel() {

    init {
        viewModelScope.launch { handleReturnFromHoliday() }
    }

    /**
     * First open after a holiday: switch to Gentle Recovery if the user asked for that when
     * planning, exactly once. A week later the finished plan is cleared.
     */
    private suspend fun handleReturnFromHoliday() {
        val settings = settingsRepository.settings.first()
        val plan = settings.holiday ?: return
        val back = plan.status(today()) as? app.mittsu.holiday.HolidayStatus.Back ?: return
        when {
            back.daysSince > 7 -> settingsRepository.setHoliday(null)
            !plan.returnHandled -> {
                if (plan.easeBackIn && settings.reviewMode != app.mittsu.domain.model.ReviewManagementMode.GENTLE_RECOVERY) {
                    settingsRepository.setReviewMode(app.mittsu.domain.model.ReviewManagementMode.GENTLE_RECOVERY)
                }
                settingsRepository.setHoliday(plan.copy(returnHandled = true))
            }
        }
    }

    /** One tap from the dashboard's suggestion. */
    fun switchToRecovery() {
        viewModelScope.launch { settingsRepository.setReviewMode(app.mittsu.domain.model.ReviewManagementMode.GENTLE_RECOVERY) }
    }


    /** The user's own target and review mode always come from settings, not the data source. */
    val state: StateFlow<DashboardUiState> = combine(
        repository.summary(),
        settingsRepository.settings,
        account?.syncStatus ?: kotlinx.coroutines.flow.flowOf(SyncStatus.Idle),
    ) { summary, settings, sync ->
        val plan = ReviewPlan.compute(
            mode = settings.reviewMode,
            dailyTarget = settings.dailyTarget,
            completedToday = summary.reviewsCompletedToday,
            dueNow = summary.reviewsDueNow,
            dueNext24h = summary.reviewsInNextDay,
            today = today(),
            recoveryStartedOn = settings.recoveryStartedOn,
            history = summary.history,
            holiday = settings.holiday,
        )
        DashboardUiState.Ready(
            summary.copy(dailyTarget = plan.todayGoal ?: settings.dailyTarget, reviewMode = settings.reviewMode, plan = plan, holidayActive = plan.onHoliday),
            sync,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState.Loading)

    /** Light refresh when the dashboard opens: skipped if the last sync was recent. */
    fun onOpen() {
        val acc = account ?: return
        if (acc.isConnected) viewModelScope.launch { acc.sync(force = false) }
    }

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                DashboardViewModel(container.dashboardRepository, container.settingsRepository, container.accountRepository)
            }
        }
    }
}
