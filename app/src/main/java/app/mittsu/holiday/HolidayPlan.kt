package app.mittsu.holiday

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A break planned in Mittsu. It only changes what Mittsu suggests (no daily goal, or a small
 * keep-warm goal). It does not pause WaniKani: only WaniKani's own Vacation Mode does that, and
 * Mittsu says Vacation Mode is on only when WaniKani's account data confirms it.
 */
@Serializable
data class HolidayPlan(
    /** ISO dates, first and last day away (inclusive). */
    val start: String,
    val end: String,
    /** A small daily goal while away, or 0 for none. */
    val keepWarm: Int = 0,
    /** Switch to Gentle Recovery automatically on the first day back. */
    val easeBackIn: Boolean = true,
    /** Set once the return has been handled, so it happens only once. */
    val returnHandled: Boolean = false,
) {
    val startDate: LocalDate get() = LocalDate.parse(start)
    val endDate: LocalDate get() = LocalDate.parse(end)

    fun status(today: LocalDate): HolidayStatus = when {
        today < startDate -> HolidayStatus.Planned(ChronoUnit.DAYS.between(today, startDate).toInt())
        today <= endDate -> HolidayStatus.Away(
            day = ChronoUnit.DAYS.between(startDate, today).toInt() + 1,
            length = length,
            daysLeft = ChronoUnit.DAYS.between(today, endDate).toInt(),
        )
        else -> HolidayStatus.Back(ChronoUnit.DAYS.between(endDate, today).toInt())
    }

    val length: Int get() = ChronoUnit.DAYS.between(startDate, endDate).toInt() + 1

    fun isAway(today: LocalDate) = status(today) is HolidayStatus.Away

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        val KEEP_WARM_OPTIONS = listOf(0, 5, 10, 20)
        private val json = Json { ignoreUnknownKeys = true }

        fun decode(raw: String): HolidayPlan? = try {
            json.decodeFromString(serializer(), raw).also { it.startDate; it.endDate }
        } catch (_: Exception) {
            null
        }

        fun of(start: LocalDate, end: LocalDate, keepWarm: Int = 0, easeBackIn: Boolean = true): HolidayPlan {
            require(!end.isBefore(start)) { "The holiday must end on or after its first day" }
            return HolidayPlan(start.toString(), end.toString(), keepWarm.coerceIn(0, 50), easeBackIn)
        }
    }
}

sealed interface HolidayStatus {
    data class Planned(val daysUntil: Int) : HolidayStatus
    data class Away(val day: Int, val length: Int, val daysLeft: Int) : HolidayStatus
    data class Back(val daysSince: Int) : HolidayStatus
}

/** What to expect around a holiday, from WaniKani's current schedule. */
object HolidayForecast {
    /**
     * Reviews already scheduled to come due between now and the last day away, i.e. what will be
     * waiting on return if WaniKani's Vacation Mode stays off. Reviews done in the meantime and
     * lessons started later add to this, so it's a lower bound.
     */
    fun reviewsDueBy(availableAts: List<Long>, endExclusiveMillis: Long): Int = availableAts.count { it < endExclusiveMillis }

    /** Lessons started this close to leaving come back as Apprentice reviews while away. */
    const val LESSON_CUTOFF_DAYS = 3
}
