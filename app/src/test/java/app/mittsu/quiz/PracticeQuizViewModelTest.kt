package app.mittsu.quiz

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.mittsu.database.MittsuDatabase
import app.mittsu.network.FakeWaniKani
import app.mittsu.repository.MemoryTokenStore
import app.mittsu.repository.SubjectRepository
import app.mittsu.repository.WaniKaniAccountRepository
import app.mittsu.settings.AppSettings
import app.mittsu.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import app.mittsu.quiz.AnswerStyle
import app.mittsu.quiz.TypedVerdict
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Existing tests expect three choices everywhere; typed answers are tested on their own. */
class FakeSettings(initial: AppSettings = AppSettings(answerStyle = AnswerStyle.ALWAYS_CHOICE)) : SettingsRepository {
    override val settings = MutableStateFlow(initial)
    override suspend fun setTheme(theme: app.mittsu.domain.model.ThemePreference) { settings.value = settings.value.copy(theme = theme) }
    override suspend fun setDifficulty(difficulty: app.mittsu.domain.model.Difficulty) { settings.value = settings.value.copy(difficulty = difficulty) }
    override suspend fun setReviewMode(mode: app.mittsu.domain.model.ReviewManagementMode) {
        settings.value = settings.value.copy(reviewMode = mode,
            recoveryStartedOn = if (mode == app.mittsu.domain.model.ReviewManagementMode.GENTLE_RECOVERY) java.time.LocalDate.now() else null)
    }
    override suspend fun setDailyTarget(target: Int) { settings.value = settings.value.copy(dailyTarget = target) }
    override suspend fun setAdaptiveDifficulty(enabled: Boolean) { settings.value = settings.value.copy(adaptiveDifficulty = enabled) }
    override suspend fun setQuizFocus(focus: QuizFocus) { settings.value = settings.value.copy(quizFocus = focus) }
    override suspend fun setRandomiseAnswers(enabled: Boolean) { settings.value = settings.value.copy(randomiseAnswers = enabled) }
    override suspend fun setAnswerStyle(style: AnswerStyle) { settings.value = settings.value.copy(answerStyle = style) }
    override suspend fun setHoliday(plan: app.mittsu.holiday.HolidayPlan?) { settings.value = settings.value.copy(holiday = plan) }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PracticeQuizViewModelTest {
    private lateinit var fake: FakeWaniKani
    private lateinit var db: MittsuDatabase

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        fake = FakeWaniKani().start()
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), MittsuDatabase::class.java)
            .allowMainThreadQueries().build()
        val tokens = MemoryTokenStore()
        val account = WaniKaniAccountRepository(tokens, fake.client(tokens::get), db)
        runBlocking { account.connect(fake.validToken); account.sync() }
        fake.requests.clear()
    }

    @After fun tearDown() { Dispatchers.resetMain(); db.close(); fake.shutdown() }

    private fun PracticeQuizViewModel.awaitPhase(match: (QuizPhase) -> Boolean) = runBlocking {
        withTimeout(10_000) { while (!match(state.value.phase)) kotlinx.coroutines.delay(20) }
    }

    /** Waits until the next question (or the summary) is on screen. */
    private fun PracticeQuizViewModel.awaitReady() = runBlocking {
        withTimeout(10_000) { while (state.value.phase == QuizPhase.Asking && state.value.answered) kotlinx.coroutines.delay(10) }
    }

    @Test fun practiceRunsToCompletionWithoutContactingWaniKani() {
        val vm = PracticeQuizViewModel(SubjectRepository(db), FakeSettings(), random = Random(1))
        vm.start()
        vm.awaitPhase { it != QuizPhase.Loading }
        // Learned subjects in the fixture: the radical 一 (meaning) and the kanji 一 (meaning + reading).
        assertEquals(2, vm.state.value.totalItems)
        var guard = 0
        while (vm.state.value.phase == QuizPhase.Asking && guard++ < 50) {
            val q = vm.state.value.question!!
            assertEquals(3, q.options.size)
            vm.select(q.correctIndex)
            vm.next()
            vm.awaitReady()
        }
        assertEquals(QuizPhase.Finished, vm.state.value.phase)
        assertEquals(3, vm.state.value.stats.answered)
        assertEquals(2, vm.state.value.completedItems)
        assertTrue("practice must never call WaniKani", fake.requests.isEmpty())
    }

    @Test fun meaningOnlyFocusAsksNoReadings() {
        val vm = PracticeQuizViewModel(SubjectRepository(db), FakeSettings(AppSettings(quizFocus = QuizFocus.MEANING_ONLY, answerStyle = AnswerStyle.ALWAYS_CHOICE)), random = Random(2))
        vm.start()
        vm.awaitPhase { it != QuizPhase.Loading }
        var guard = 0
        while (vm.state.value.phase == QuizPhase.Asking && guard++ < 200) {
            assertEquals(QuestionType.MEANING, vm.state.value.question!!.type)
            vm.select(0); vm.next(); vm.awaitReady()
        }
    }

    @Test fun emptyCacheExplainsWhatToDo() {
        db.clearAllTables()
        val vm = PracticeQuizViewModel(SubjectRepository(db), FakeSettings())
        vm.start()
        vm.awaitPhase { it != QuizPhase.Loading }
        assertTrue(vm.state.value.phase is QuizPhase.Unavailable)
    }

    @Test fun alwaysTypeAsksTypedQuestionsAndChecksThem() {
        val vm = PracticeQuizViewModel(SubjectRepository(db), FakeSettings(AppSettings(answerStyle = AnswerStyle.ALWAYS_TYPE)), random = Random(1))
        vm.start()
        vm.awaitPhase { it != QuizPhase.Loading }
        var guard = 0
        var sawWrong = false
        while (vm.state.value.phase == QuizPhase.Asking && guard++ < 50) {
            val q = vm.state.value.question!!
            assertTrue(q.isTyped)
            assertTrue(q.options.isEmpty())
            if (!sawWrong) {
                vm.submitTyped(if (q.type == QuestionType.READING) "ぬぬぬ" else "zzzzzz")
                sawWrong = true
                assertEquals(TypedVerdict.WRONG, vm.state.value.typedVerdict)
                assertTrue(vm.state.value.answered)
            } else {
                // Readings are typed in romaji: "ichi" for いち.
                val answer = if (q.type == QuestionType.READING) toRomaji(q.subject.primaryReading!!) else q.subject.primaryMeaning
                vm.submitTyped(answer)
                assertTrue("${q.type} $answer", vm.state.value.answeredCorrectly)
            }
            vm.next()
            vm.awaitReady()
        }
        assertEquals(QuizPhase.Finished, vm.state.value.phase)
        assertEquals(1, vm.state.value.stats.incorrect)
        assertTrue(fake.requests.isEmpty())
    }

    @Test fun skipPutsTheQuestionBackWithoutCountingIt() {
        val vm = PracticeQuizViewModel(SubjectRepository(db), FakeSettings(), random = Random(1))
        vm.start()
        vm.awaitPhase { it != QuizPhase.Loading }
        val first = vm.state.value.question!!
        assertTrue(vm.state.value.canSkip)
        vm.skip()
        vm.awaitPhase { vm.state.value.question != first }
        assertEquals(0, vm.state.value.stats.answered)
        // Everything, including the skipped question, is still asked.
        var guard = 0
        while (vm.state.value.phase == QuizPhase.Asking && guard++ < 50) {
            vm.select(vm.state.value.question!!.correctIndex); vm.next(); vm.awaitReady()
        }
        assertEquals(3, vm.state.value.stats.answered)
        assertEquals(2, vm.state.value.completedItems)
    }
}

/** Test helper: the simple romaji of a hiragana reading. */
internal fun toRomaji(kana: String): String {
    val map = mapOf('い' to "i", 'ち' to "chi", 'に' to "ni", 'さ' to "sa", 'ん' to "nn", 'ひ' to "hi", 'と' to "to", 'つ' to "tsu", 'じ' to "ji", 'ょ' to "yo",
        'う' to "u", 'お' to "o", 'あ' to "a", 'え' to "e", 'か' to "ka", 'き' to "ki", 'く' to "ku", 'こ' to "ko", 'し' to "shi", 'す' to "su", 'た' to "ta", 'だ' to "da",
        'ふ' to "fu", 'み' to "mi", 'や' to "ya", 'ゆ' to "yu", 'よ' to "yo", 'ろ' to "ro", 'り' to "ri", 'る' to "ru", 'ご' to "go", 'ぐ' to "gu")
    return kana.map { map[it] ?: error("no romaji for $it in $kana") }.joinToString("")
}
