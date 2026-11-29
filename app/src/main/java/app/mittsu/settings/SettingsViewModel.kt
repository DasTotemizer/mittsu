package app.mittsu.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.mittsu.AppContainer
import app.mittsu.domain.model.ConnectionState
import app.mittsu.domain.model.Difficulty
import app.mittsu.domain.model.SyncStatus
import app.mittsu.repository.AccountRepository
import app.mittsu.domain.model.ReviewManagementMode
import app.mittsu.domain.model.ThemePreference
import app.mittsu.quiz.QuizFocus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: SettingsRepository,
    private val account: AccountRepository,
    unsentCount: kotlinx.coroutines.flow.Flow<Int> = kotlinx.coroutines.flow.flowOf(0),
) : ViewModel() {
    /** Finished here but not yet on WaniKani: lost if the account is disconnected now. */
    val unsent: StateFlow<Int> = unsentCount.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val connection: StateFlow<ConnectionState> =
        account.connection.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionState.Disconnected)
    val syncStatus: StateFlow<SyncStatus> = account.syncStatus

    fun syncNow() = launchSet { account.sync(force = true) }
    fun disconnect() = launchSet { account.disconnect() }

    val settings: StateFlow<AppSettings> =
        repository.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setTheme(value: ThemePreference) = launchSet { repository.setTheme(value) }
    fun setDifficulty(value: Difficulty) = launchSet { repository.setDifficulty(value) }
    fun setReviewMode(value: ReviewManagementMode) = launchSet { repository.setReviewMode(value) }
    fun setDailyTarget(value: Int) = launchSet { repository.setDailyTarget(value) }
    fun setAdaptive(value: Boolean) = launchSet { repository.setAdaptiveDifficulty(value) }
    fun setQuizFocus(value: QuizFocus) = launchSet { repository.setQuizFocus(value) }
    fun setRandomise(value: Boolean) = launchSet { repository.setRandomiseAnswers(value) }
    fun setAnswerStyle(value: app.mittsu.quiz.AnswerStyle) = launchSet { repository.setAnswerStyle(value) }

    private fun launchSet(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val unsent = kotlinx.coroutines.flow.combine(container.reviewRepository.outstanding(), container.lessonRepository.outstanding()) { r, l ->
                    r.count { it.status == app.mittsu.database.ReviewStatus.PENDING } + l.count { it.status == app.mittsu.database.ReviewStatus.PENDING }
                }
                SettingsViewModel(container.settingsRepository, container.accountRepository, unsent)
            }
        }
    }
}
