package app.mittsu.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.mittsu.domain.model.Difficulty
import app.mittsu.domain.model.ReviewManagementMode
import app.mittsu.domain.model.ThemePreference
import app.mittsu.quiz.AnswerStyle
import app.mittsu.quiz.QuizFocus
import app.mittsu.holiday.HolidayPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class AppSettings(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val reviewMode: ReviewManagementMode = ReviewManagementMode.DAILY_BALANCE,
    val dailyTarget: Int = DEFAULT_DAILY_TARGET,
    val adaptiveDifficulty: Boolean = false,
    val quizFocus: QuizFocus = QuizFocus.MIXED,
    val randomiseAnswers: Boolean = true,
    /** Choices or typing in reviews and practice. Lessons always use choices. */
    val answerStyle: AnswerStyle = AnswerStyle.BY_STAGE,
    /** The day Gentle Recovery was switched on; its daily goal ramps up from here. */
    val recoveryStartedOn: java.time.LocalDate? = null,
    /** Holiday Mode, planned in Mittsu. Separate from WaniKani's own Vacation Mode. */
    val holiday: HolidayPlan? = null,
) {
    companion object {
        const val DEFAULT_DAILY_TARGET = 50
        val TARGET_RANGE = 10..150
    }
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setTheme(theme: ThemePreference)
    suspend fun setDifficulty(difficulty: Difficulty)
    suspend fun setReviewMode(mode: ReviewManagementMode)
    suspend fun setDailyTarget(target: Int)
    suspend fun setAdaptiveDifficulty(enabled: Boolean)
    suspend fun setQuizFocus(focus: QuizFocus)
    suspend fun setRandomiseAnswers(enabled: Boolean)
    suspend fun setAnswerStyle(style: AnswerStyle)
    suspend fun setHoliday(plan: HolidayPlan?)
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "mittsu_settings")

/** Non-secret preferences. The API token is NOT stored here; see the secure store (Phase 2). */
class DataStoreSettingsRepository(context: Context) : SettingsRepository {
    private val store = context.applicationContext.settingsStore

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val difficulty = stringPreferencesKey("difficulty")
        val reviewMode = stringPreferencesKey("review_mode")
        val dailyTarget = intPreferencesKey("daily_target")
        val adaptive = booleanPreferencesKey("adaptive_difficulty")
        val focus = stringPreferencesKey("quiz_focus")
        val randomise = booleanPreferencesKey("randomise_answers")
        val answerStyle = stringPreferencesKey("answer_style")
        val recoveryStart = stringPreferencesKey("recovery_started_on")
        val holiday = stringPreferencesKey("holiday_plan")
    }

    override val settings: Flow<AppSettings> = store.data.map { p ->
        AppSettings(
            theme = p[Keys.theme].toEnum(ThemePreference.SYSTEM),
            difficulty = p[Keys.difficulty].toEnum(Difficulty.NORMAL),
            reviewMode = p[Keys.reviewMode].toEnum(ReviewManagementMode.DAILY_BALANCE),
            dailyTarget = (p[Keys.dailyTarget] ?: AppSettings.DEFAULT_DAILY_TARGET)
                .coerceIn(AppSettings.TARGET_RANGE),
            adaptiveDifficulty = p[Keys.adaptive] ?: false,
            quizFocus = p[Keys.focus].toEnum(QuizFocus.MIXED),
            randomiseAnswers = p[Keys.randomise] ?: true,
            answerStyle = p[Keys.answerStyle].toEnum(AnswerStyle.BY_STAGE),
            holiday = p[Keys.holiday]?.let(HolidayPlan::decode),
            recoveryStartedOn = p[Keys.recoveryStart]?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() },
        )
    }

    override suspend fun setTheme(theme: ThemePreference) { store.edit { it[Keys.theme] = theme.name } }
    override suspend fun setDifficulty(difficulty: Difficulty) { store.edit { it[Keys.difficulty] = difficulty.name } }
    override suspend fun setReviewMode(mode: ReviewManagementMode) {
        store.edit {
            val was = it[Keys.reviewMode]
            it[Keys.reviewMode] = mode.name
            // Gentle Recovery ramps up from the day it is switched on.
            if (mode == ReviewManagementMode.GENTLE_RECOVERY) {
                if (was != mode.name || it[Keys.recoveryStart] == null) it[Keys.recoveryStart] = java.time.LocalDate.now().toString()
            } else it.remove(Keys.recoveryStart)
        }
    }
    override suspend fun setDailyTarget(target: Int) {
        store.edit { it[Keys.dailyTarget] = target.coerceIn(AppSettings.TARGET_RANGE) }
    }
    override suspend fun setAdaptiveDifficulty(enabled: Boolean) { store.edit { it[Keys.adaptive] = enabled } }
    override suspend fun setQuizFocus(focus: QuizFocus) { store.edit { it[Keys.focus] = focus.name } }
    override suspend fun setRandomiseAnswers(enabled: Boolean) { store.edit { it[Keys.randomise] = enabled } }
    override suspend fun setAnswerStyle(style: AnswerStyle) { store.edit { it[Keys.answerStyle] = style.name } }
    override suspend fun setHoliday(plan: HolidayPlan?) {
        store.edit { if (plan == null) it.remove(Keys.holiday) else it[Keys.holiday] = plan.encode() }
    }
}

private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
    this?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default
