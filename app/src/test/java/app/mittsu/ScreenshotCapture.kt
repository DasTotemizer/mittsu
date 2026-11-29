package app.mittsu

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mittsu.dashboard.DashboardActions
import app.mittsu.dashboard.DashboardScreen
import app.mittsu.dashboard.DashboardUiState
import app.mittsu.domain.model.ThemePreference
import app.mittsu.repository.SampleDashboardRepository
import app.mittsu.ui.theme.MittsuTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Renders the dashboard to PNG for design review. Skipped unless -Pmittsu.screenshots=<dir> is given:
 *   ./gradlew :app:testDebugUnitTest --tests '*ScreenshotCapture*' -Pmittsu.screenshots=/tmp/shots
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1400dp-xxhdpi")
class ScreenshotCapture {
    @get:Rule val compose = createComposeRule()
    private val outDir = System.getProperty("mittsu.screenshots")

    private val sample = runBlocking { SampleDashboardRepository().summary().first() }

    private fun shoot(name: String, theme: ThemePreference) = shootContent(name, theme) {
        DashboardScreen(DashboardUiState.Ready(sample), DashboardActions())
    }

    private fun shootContent(name: String, theme: ThemePreference, content: @androidx.compose.runtime.Composable () -> Unit) {
        assumeTrue(outDir != null)
        compose.mainClock.autoAdvance = true
        compose.setContent {
            MittsuTheme(theme) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        File(outDir!!).mkdirs()
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun dashboardLight() = shoot("dashboard-light", ThemePreference.LIGHT)
    @Test fun dashboardDark() = shoot("dashboard-dark", ThemePreference.DARK)

    private val quizQuestion = app.mittsu.quiz.QuestionGenerator(app.mittsu.quiz.TestSubjects.all, kotlin.random.Random(4))
        .generate(app.mittsu.quiz.TestSubjects.dai, app.mittsu.quiz.QuestionType.MEANING, app.mittsu.domain.model.Difficulty.HARD)
    private val quizState = app.mittsu.quiz.QuizUiState(app.mittsu.quiz.QuizPhase.Asking, quizQuestion, questionNumber = 4, completedItems = 3, totalItems = 10, difficulty = app.mittsu.domain.model.Difficulty.HARD)

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun quizLight() = shootContent("quiz-light", ThemePreference.LIGHT) {
        app.mittsu.quiz.QuizScreen(quizState, app.mittsu.quiz.practiceMode(), {}, {}, {}, {}, {})
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun quizAnsweredDark() = shootContent("quiz-answered-dark", ThemePreference.DARK) {
        val wrong = (quizQuestion.correctIndex + 1) % 3
        app.mittsu.quiz.QuizScreen(
            quizState.copy(selected = wrong, explanation = app.mittsu.quiz.Explanation.after(quizQuestion, wrong)),
            app.mittsu.quiz.practiceMode(), {}, {}, {}, {}, {},
        )
    }

    @Test fun connectLight() = shootContent("connect-light", ThemePreference.LIGHT) {
        app.mittsu.settings.ConnectScreen(
            state = app.mittsu.settings.ConnectUiState(token = "00000000-1111-2222-3333-444444444444"),
            onTokenChange = {}, onConnect = {}, onOpenTokenPage = {}, onDone = {}, onBack = {},
        )
    }

    @Test fun connectedDashboardDark() = shootContent("dashboard-connected-dark", ThemePreference.DARK) {
        DashboardScreen(
            DashboardUiState.Ready(
                sample.copy(isSampleData = false, totalOutstandingReviews = sample.reviewsDueNow,
                    accuracyCaption = "All-time accuracy from WaniKani's review statistics"),
                app.mittsu.domain.model.SyncStatus.Failed("Could not reach WaniKani. Check your connection.", needsReconnect = false),
            ),
            DashboardActions(),
        )
    }

    private val reviewsState = app.mittsu.reviews.ReviewsUiState(
        loading = false, ready = 64, excluded = 2, sizeOptions = app.mittsu.reviews.SessionSize.options(64), selectedSize = 20,
        completedToday = 30, dailyTarget = 50, waitingToSend = 1, hasSavedSession = false,
        plan = app.mittsu.domain.model.ReviewPlan.compute(app.mittsu.domain.model.ReviewManagementMode.DAILY_BALANCE, 50, 30, 66, 0, java.time.LocalDate.of(2026, 11, 28)),
    )

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun reviewsLight() = shootContent("reviews-light", ThemePreference.LIGHT) {
        app.mittsu.reviews.ReviewsScreen(reviewsState, app.mittsu.reviews.ReviewsActions())
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun reviewQuizDark() = shootContent("review-quiz-dark", ThemePreference.DARK) {
        app.mittsu.quiz.QuizScreen(quizState, app.mittsu.quiz.realMode(), {}, {}, {}, {}, {})
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun reviewSummaryLight() = shootContent("review-summary-light", ThemePreference.LIGHT) {
        app.mittsu.quiz.QuizScreen(
            app.mittsu.quiz.QuizUiState(
                phase = app.mittsu.quiz.QuizPhase.Finished, completedItems = 20, totalItems = 20, durationMillis = 412_000,
                stats = app.mittsu.quiz.SessionStats(answered = 41, correct = 36, meaningCorrect = 20, meaningIncorrect = 2, readingCorrect = 16, readingIncorrect = 3),
                submission = app.mittsu.quiz.SubmissionSummary(sent = 20),
            ),
            app.mittsu.quiz.realMode(), {}, {}, {}, {}, {},
        )
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun lessonCardLight() = shootContent("lesson-card-light", ThemePreference.LIGHT) {
        app.mittsu.lessons.LessonsScreen(
            app.mittsu.lessons.LessonUiState(step = app.mittsu.lessons.LessonStep.TEACHING, batch = listOf(app.mittsu.lessons.sampleCard, app.mittsu.lessons.sampleCard, app.mittsu.lessons.sampleCard), cardIndex = 1),
            app.mittsu.lessons.LessonActions(),
        )
    }

    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    @Test fun lessonsOverviewDark() = shootContent("lessons-dark", ThemePreference.DARK) {
        app.mittsu.lessons.LessonsScreen(
            app.mittsu.lessons.LessonUiState(step = app.mittsu.lessons.LessonStep.OVERVIEW, available = 17, excluded = 1),
            app.mittsu.lessons.LessonActions(),
        )
    }

    @Test fun practiceLight() = shootContent("practice-light", ThemePreference.LIGHT) {
        app.mittsu.quiz.PracticeScreen(
            app.mittsu.quiz.PracticeSetupState(loaded = true, filters = app.mittsu.quiz.PracticeFilters(minLevel = 3, maxLevel = 9, weakOnly = true), matching = 42, learned = 880, maxLevel = 14),
            app.mittsu.quiz.PracticeActions(),
        )
    }

    @Test fun dashboardRecoveryLight() = shootContent("dashboard-recovery-light", ThemePreference.LIGHT) {
        val start = java.time.LocalDate.of(2026, 11, 25)
        val plan = app.mittsu.domain.model.ReviewPlan.compute(
            app.mittsu.domain.model.ReviewManagementMode.GENTLE_RECOVERY, 60, 12, 412, 35, java.time.LocalDate.of(2026, 11, 28), start,
            listOf(app.mittsu.domain.model.DayCount(start, 30), app.mittsu.domain.model.DayCount(start.plusDays(1), 41), app.mittsu.domain.model.DayCount(start.plusDays(2), 44)),
        )
        DashboardScreen(
            DashboardUiState.Ready(sample.copy(isSampleData = false, reviewsDueNow = 412, totalOutstandingReviews = 412, reviewsCompletedToday = 12,
                dailyTarget = plan.todayGoal!!, reviewMode = plan.mode, plan = plan)),
            DashboardActions(),
        )
    }

    @Test fun holidayLight() = shootContent("holiday-light", ThemePreference.LIGHT) {
        val today = java.time.LocalDate.of(2026, 11, 28)
        val plan = app.mittsu.holiday.HolidayPlan.of(today.plusDays(22), today.plusDays(31), keepWarm = 5)
        app.mittsu.holiday.HolidayScreen(
            app.mittsu.holiday.HolidayUiState(today = today, connected = true, saved = plan, status = plan.status(today),
                draft = app.mittsu.holiday.HolidayDraft(plan.startDate, plan.endDate, 5, true), reviewsWaitingOnReturn = 186),
            app.mittsu.holiday.HolidayActions(),
        )
    }

    @Test fun holidayAwayDark() = shootContent("holiday-away-dark", ThemePreference.DARK) {
        val today = java.time.LocalDate.of(2026, 11, 28)
        val plan = app.mittsu.holiday.HolidayPlan.of(today.minusDays(3), today.plusDays(6))
        app.mittsu.holiday.HolidayScreen(
            app.mittsu.holiday.HolidayUiState(today = today, connected = true, saved = plan, status = plan.status(today),
                draft = app.mittsu.holiday.HolidayDraft(plan.startDate, plan.endDate, 0, true), reviewsWaitingOnReturn = 240,
                vacationSince = java.time.Instant.parse("2026-11-25T08:00:00Z")),
            app.mittsu.holiday.HolidayActions(),
        )
    }

    @Test fun progressLight() = shootContent("progress-light", ThemePreference.LIGHT) {
        app.mittsu.stats.StatsScreen(app.mittsu.stats.ProgressUiState.Ready(app.mittsu.stats.ProgressSamples.stats()), app.mittsu.stats.ProgressActions())
    }

    @Test fun progressDark() = shootContent("progress-dark", ThemePreference.DARK) {
        app.mittsu.stats.StatsScreen(app.mittsu.stats.ProgressUiState.Ready(app.mittsu.stats.ProgressSamples.stats()), app.mittsu.stats.ProgressActions())
    }
}
