package app.mittsu.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mittsu.AppContainer
import app.mittsu.database.MittsuDatabase
import app.mittsu.domain.model.ConnectionState
import app.mittsu.repository.AccountRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

sealed interface ProgressUiState {
    data object Loading : ProgressUiState
    data object NotConnected : ProgressUiState
    data class Ready(val stats: ProgressStats) : ProgressUiState
}

/** Reads everything from the local cache, so Progress works offline. */
class ProgressRepository(private val db: MittsuDatabase) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun stats(clock: () -> Long, zone: ZoneId): Flow<ProgressStats> = combine(
        db.users().observe(),
        db.assignments().observeVisible(),
        db.reviewStatistics().observeVisible(),
        db.dailyLog().observeAll(),
        db.subjects().observeCount().distinctUntilChanged(),
    ) { user, assignments, statistics, log, _ -> Inputs(user?.level, assignments, statistics, log) }
        .mapLatest { i ->
            ProgressStats.compute(i.level, db.subjects().byLevels(1, 60), i.assignments, i.statistics, i.log, Instant.ofEpochMilli(clock()), zone)
        }
        .flowOn(Dispatchers.Default)

    private data class Inputs(
        val level: Int?,
        val assignments: List<app.mittsu.database.AssignmentEntity>,
        val statistics: List<app.mittsu.database.ReviewStatisticEntity>,
        val log: List<app.mittsu.database.DailyLogEntity>,
    )
}

class ProgressViewModel(
    repository: ProgressRepository,
    private val account: AccountRepository,
    private val onPractiseWeak: () -> Unit = {},
    clock: () -> Long = System::currentTimeMillis,
    zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    val state: StateFlow<ProgressUiState> = combine(account.connection, repository.stats(clock, zone)) { connection, stats ->
        if (connection !is ConnectionState.Connected) ProgressUiState.NotConnected else ProgressUiState.Ready(stats)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState.Loading)

    /** Refreshes from WaniKani if it has been a while; the screen updates as the cache does. */
    fun onOpen() {
        if (account.isConnected) viewModelScope.launch { account.sync(force = false) }
    }

    /** Sets custom practice to weak subjects only, ready to start. */
    fun practiseWeak() = onPractiseWeak()

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                ProgressViewModel(container.progressRepository, container.accountRepository, onPractiseWeak = {
                    container.practiceFilters.value = app.mittsu.quiz.PracticeFilters(weakOnly = true, size = container.practiceFilters.value.size)
                })
            }
        }
    }
}
