package app.mittsu.quiz

import app.mittsu.domain.model.Difficulty
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class KanaInputTest {
    private fun final(s: String) = KanaInput.convert(s, final = true)

    @Test fun basicSyllables() {
        assertEquals("いち", final("ichi"))
        assertEquals("じんこう", final("jinkou"))
        assertEquals("じんこう", final("zinkou"))
        assertEquals("おおきい", final("ookii"))
        assertEquals("ありがとう", final("arigatou"))
        assertEquals("ふたつ", final("futatsu"))
        assertEquals("ふたつ", final("hutatu"))
    }

    @Test fun yoonAndSmallTsu() {
        assertEquals("じょう", final("jou"))
        assertEquals("じょう", final("jyou"))
        assertEquals("きゅう", final("kyuu"))
        assertEquals("しゃしん", final("shashin"))
        assertEquals("がっこう", final("gakkou"))
        assertEquals("まっちゃ", final("maccha"))
        assertEquals("ちょっと", final("chotto"))
    }

    @Test fun theLetterN() {
        assertEquals("さん", final("san"))
        assertEquals("さn", KanaInput.convert("san"))
        assertEquals("さん", KanaInput.convert("sann"))
        assertEquals("こんにちは", final("konnnichiha"))
        assertEquals("きんえん", final("kin'en"))
        assertEquals("きねん", final("kinen"))
        assertEquals("さんぽ", final("sanpo"))
        assertEquals("こんや", final("konnya"))
        assertEquals("にゃ", final("nya"))
    }

    @Test fun unfinishedSyllablesStayAsTypedUntilSubmitted() {
        assertEquals("k", KanaInput.convert("k"))
        assertEquals("いky", KanaInput.convert("iky"))
        assertEquals("いsh", KanaInput.convert("ish"))
        assertEquals("いし", KanaInput.convert("ishi"))
    }

    @Test fun uppercaseGivesKatakanaAndKanaPassesThrough() {
        assertEquals("カコウ", final("KAKOU"))
        assertEquals("コーヒー", final("KO-HI-"))
        assertEquals("ひらがな", final("ひらがな"))
        assertEquals("いちに", final("いちni"))
    }

    @Test fun leftoverLatinIsDetected() {
        assertTrue(KanaInput.hasLatin(final("kq")))
        assertFalse(KanaInput.hasLatin(final("kana")))
    }
}

class AnswerCheckerTest {
    private val s = TestSubjects

    @Test fun meaningsIgnoreCaseAndFillerAndAcceptSynonyms() {
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.dai, QuestionType.MEANING, "big"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.dai, QuestionType.MEANING, " LARGE "))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.ichi, QuestionType.MEANING, "1"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.hitori, QuestionType.MEANING, "one person"))
    }

    @Test fun smallTyposInLongerMeaningsAreForgiven() {
        assertEquals(TypedVerdict.CLOSE, AnswerChecker.check(s.jinkou, QuestionType.MEANING, "popluation"))
        assertEquals(TypedVerdict.CLOSE, AnswerChecker.check(s.yama, QuestionType.MEANING, "mountian"))
        // Short meanings must be exact.
        assertEquals(TypedVerdict.WRONG, AnswerChecker.check(s.inu, QuestionType.MEANING, "dot"))
        assertEquals(TypedVerdict.WRONG, AnswerChecker.check(s.jinkou, QuestionType.MEANING, "people"))
    }

    @Test fun blacklistedMeaningsAreWrongEvenIfClose() {
        val subject = s.jinkou.copy(blacklistMeanings = listOf("Populations"))
        assertEquals(TypedVerdict.WRONG, AnswerChecker.check(subject, QuestionType.MEANING, "populations"))
    }

    @Test fun shownButNotAcceptedMeaningsDontCountWhenTyped() {
        val subject = s.dai.copy(typedMeanings = listOf("Big"))
        assertEquals(TypedVerdict.WRONG, AnswerChecker.check(subject, QuestionType.MEANING, "large"))
    }

    @Test fun aReadingTypedForTheMeaningGetsAnotherTry() {
        val v = AnswerChecker.check(s.yamaVocab, QuestionType.MEANING, "yama")
        assertEquals(TypedVerdict.READING_FOR_MEANING, v)
        assertFalse(v.isFinal)
    }

    @Test fun readingsFromRomajiOrKana() {
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.ichi, QuestionType.READING, "ichi"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.ichi, QuestionType.READING, "いち"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.ichi, QuestionType.READING, "イチ"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.san, QuestionType.READING, "san"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.dai, QuestionType.READING, "dai"))
        assertEquals(TypedVerdict.CORRECT, AnswerChecker.check(s.kakouKatakana, QuestionType.READING, "kakou"))
        assertEquals(TypedVerdict.WRONG, AnswerChecker.check(s.ichi, QuestionType.READING, "ni"))
    }

    @Test fun theOtherReadingOfAKanjiGetsAnotherTry() {
        val v = AnswerChecker.check(s.ichi, QuestionType.READING, "hito")
        assertEquals(TypedVerdict.OTHER_READING, v)
        assertFalse(v.isFinal)
        assertTrue(v.retryHint!!.isNotEmpty())
    }

    @Test fun romajiThatIsntKanaGetsAnotherTry() {
        assertEquals(TypedVerdict.NOT_KANA, AnswerChecker.check(s.ichi, QuestionType.READING, "ichx"))
        assertEquals(TypedVerdict.EMPTY, AnswerChecker.check(s.ichi, QuestionType.READING, "  "))
        assertEquals(TypedVerdict.EMPTY, AnswerChecker.check(s.ichi, QuestionType.MEANING, ""))
    }

    @Test fun toleranceSteps() {
        assertEquals(0, AnswerChecker.typoTolerance(3))
        assertEquals(1, AnswerChecker.typoTolerance(5))
        assertEquals(2, AnswerChecker.typoTolerance(7))
        assertEquals(3, AnswerChecker.typoTolerance(10))
    }

    @Test fun typedQuestionsKnowTheirAnswer() {
        val q = typedQuestion(s.dai, QuestionType.READING, Difficulty.NORMAL)
        assertTrue(q.isTyped)
        assertEquals("たい", q.correctAnswer)
    }

    @Test fun answerStyleBySrsStage() {
        assertFalse(AnswerStyle.BY_STAGE.typedAt(4))
        assertTrue(AnswerStyle.BY_STAGE.typedAt(5))
        assertTrue(AnswerStyle.ALWAYS_TYPE.typedAt(1))
        assertFalse(AnswerStyle.ALWAYS_CHOICE.typedAt(9))
    }
}

class QuizSessionSkipTest {
    private fun items(n: Int) = (1..n).map { SessionItem(it.toLong(), needsMeaning = true, needsReading = false) }

    @Test fun skipMovesTheQuestionLaterWithoutCounting() {
        val session = QuizSession.start(items(6), 0, Random(1), shuffle = false)
        val first = session.current
        assertTrue(session.skip())
        assertTrue(session.current != first)
        assertEquals(0, session.stats.answered)
        assertEquals(6, session.remainingQuestions)
        var guard = 0
        while (!session.isFinished && guard++ < 20) session.answer(true)
        assertEquals(6, session.completedItems)
        assertEquals(6, session.stats.correct)
    }

    @Test fun theLastQuestionCantBeSkipped() {
        val session = QuizSession.start(items(1), 0, Random(1))
        assertFalse(session.canSkip)
        assertFalse(session.skip())
        assertTrue(session.current != null)
    }

    @Test fun oldSnapshotsWithoutTheTypedFieldStillLoad() {
        val json = """{"subjectId":1,"needsMeaning":true,"needsReading":false}"""
        val item = kotlinx.serialization.json.Json.decodeFromString(SessionItem.serializer(), json)
        assertFalse(item.typed)
        assertNull(item.assignmentId)
    }
}
