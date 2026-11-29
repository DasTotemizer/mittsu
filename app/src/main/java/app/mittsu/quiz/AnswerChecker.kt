package app.mittsu.quiz

/** Result of checking a typed answer, following WaniKani's own rules as closely as possible. */
enum class TypedVerdict(val isFinal: Boolean, val isCorrect: Boolean) {
    /** Exactly one of the accepted answers (after normalisation). */
    CORRECT(true, true),
    /** A small typo in a meaning: counted correct, the right spelling is shown. */
    CLOSE(true, true),
    WRONG(true, false),
    /** A real reading of this kanji, but not the one WaniKani asks for here: try again, not counted. */
    OTHER_READING(false, false),
    /** A reading typed where the meaning was asked: try again, not counted. */
    READING_FOR_MEANING(false, false),
    /** The reading still has romaji in it (or kanji): fix it and try again, not counted. */
    NOT_KANA(false, false),
    /** Nothing typed. */
    EMPTY(false, false),
    ;

    /** The hint shown under the field when the answer is sent back for another try. */
    val retryHint: String?
        get() = when (this) {
            OTHER_READING -> "That's another reading of this kanji. WaniKani wants a different one here."
            READING_FOR_MEANING -> "That's the reading. Type the meaning in English."
            NOT_KANA -> "Type the reading in kana. Romaji turns into kana as you type."
            else -> null
        }
}

/** Checks typed answers. Pure logic, no Android dependencies. */
object AnswerChecker {

    fun check(subject: QuizSubject, type: QuestionType, input: String): TypedVerdict = when (type) {
        QuestionType.MEANING -> checkMeaning(subject, input)
        QuestionType.READING -> checkReading(subject, input)
    }

    private fun checkMeaning(subject: QuizSubject, input: String): TypedVerdict {
        val answer = AnswerText.normaliseMeaning(input)
        if (answer.isEmpty()) return TypedVerdict.EMPTY
        if (answer in subject.blacklistMeanings.map(AnswerText::normaliseMeaning)) return TypedVerdict.WRONG
        val accepted = subject.typedMeaningForms
        if (answer in accepted) return TypedVerdict.CORRECT
        // Romaji (or kana) of the subject's reading typed into the meaning field.
        val asKana = AnswerText.normaliseReading(KanaInput.convert(input.trim().lowercase().replace(" ", ""), final = true))
        if (AnswerText.isKana(asKana) && asKana in subject.allReadingForms) return TypedVerdict.READING_FOR_MEANING
        val tolerance = typoTolerance(answer.length)
        if (tolerance > 0 && accepted.any { AnswerText.levenshtein(answer, it) <= tolerance }) return TypedVerdict.CLOSE
        return TypedVerdict.WRONG
    }

    private fun checkReading(subject: QuizSubject, input: String): TypedVerdict {
        val converted = KanaInput.convert(input.trim(), final = true).replace(" ", "").replace("　", "")
        if (converted.isEmpty()) return TypedVerdict.EMPTY
        val answer = AnswerText.normaliseReading(converted)
        if (!AnswerText.isKana(answer)) return TypedVerdict.NOT_KANA
        if (answer in subject.acceptedReadings.map(AnswerText::normaliseReading)) return TypedVerdict.CORRECT
        if (answer in subject.otherReadings.map(AnswerText::normaliseReading)) return TypedVerdict.OTHER_READING
        return TypedVerdict.WRONG
    }

    /**
     * How many letters may be off in a meaning, by its length. Same steps WaniKani uses:
     * up to 3 letters must be exact, 4–5 allow one, 6–7 allow two, longer allow a little more.
     */
    fun typoTolerance(length: Int): Int = when {
        length <= 3 -> 0
        length <= 5 -> 1
        length <= 7 -> 2
        else -> 2 + length / 7
    }
}
