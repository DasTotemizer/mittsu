package app.mittsu.stats

import app.mittsu.database.AssignmentEntity
import app.mittsu.database.DailyLogEntity
import app.mittsu.database.ReviewStatisticEntity
import app.mittsu.database.SubjectEntity
import app.mittsu.domain.model.SrsDistribution
import app.mittsu.repository.DashboardCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** One day of Mittsu's own log (reviews and lessons finished in this app). */
data class DayActivity(val date: LocalDate, val reviews: Int, val perfect: Int, val lessons: Int)

/** Kanji passed on the current level. WaniKani levels up at 90% of them. */
data class LevelProgress(val level: Int, val kanjiPassed: Int, val kanjiTotal: Int) {
    val needed: Int get() = kotlin.math.ceil(kanjiTotal * PASS_SHARE).toInt()
    val fraction: Float get() = if (needed == 0) 0f else (kanjiPassed.toFloat() / needed).coerceIn(0f, 1f)
    val remaining: Int get() = (needed - kanjiPassed).coerceAtLeast(0)

    companion object { const val PASS_SHARE = 0.9 }
}

data class WeakSubject(val subjectId: Long, val characters: String, val meaning: String, val type: String, val percentCorrect: Int)

data class ProgressStats(
    val level: LevelProgress?,
    val srs: SrsDistribution,
    /** All-time, from WaniKani's review statistics. Null with nothing answered yet. */
    val meaningAccuracy: Int?,
    val readingAccuracy: Int?,
    /** The last [DAYS] days, oldest first, with empty days filled in. */
    val days: List<DayActivity>,
    val reviewsThisWeek: Int,
    val reviewsLast30Days: Int,
    val lessonsLast30Days: Int,
    /** Days in a row with at least one review in Mittsu, up to today (or yesterday, if not yet today). */
    val streak: Int,
    /** Share of reviews in the last [DAYS] days answered right first time, from Mittsu's log. */
    val recentPerfect: Int?,
    val dueNow: Int,
    /** Reviews coming due on each of the next 7 days (today's rest first). */
    val upcoming: List<Pair<LocalDate, Int>>,
    val weakest: List<WeakSubject>,
) {
    val isEmpty: Boolean get() = srs.total == 0 && days.all { it.reviews == 0 && it.lessons == 0 }

    companion object {
        const val DAYS = 14
        const val WEAKEST = 5

        fun compute(
            userLevel: Int?,
            subjects: List<SubjectEntity>,
            assignments: List<AssignmentEntity>,
            statistics: List<ReviewStatisticEntity>,
            log: List<DailyLogEntity>,
            now: Instant,
            zone: ZoneId,
        ): ProgressStats {
            val today = now.atZone(zone).toLocalDate()
            val subjectById = subjects.associateBy { it.id }

            val level = userLevel?.let { lvl ->
                val kanji = subjects.filter { it.level == lvl && it.type == "kanji" }.map { it.id }.toSet()
                val passed = assignments.count { it.subjectId in kanji && it.passedAt != null }
                LevelProgress(lvl, passed, kanji.size).takeIf { kanji.isNotEmpty() }
            }

            val started = assignments.filter { it.startedAt != null && it.srsStage > 0 }
            val srs = SrsDistribution.fromStages(started.map { it.srsStage })

            fun pct(right: Int, wrong: Int) = if (right + wrong == 0) null else (100.0 * right / (right + wrong)).roundToInt()
            val meaning = pct(statistics.sumOf { it.meaningCorrect }, statistics.sumOf { it.meaningIncorrect })
            val reading = pct(statistics.sumOf { it.readingCorrect }, statistics.sumOf { it.readingIncorrect })

            val byDate = log.mapNotNull { e -> runCatching { LocalDate.parse(e.date) }.getOrNull()?.let { it to e } }.toMap()
            fun day(d: LocalDate) = byDate[d].let { DayActivity(d, it?.reviews ?: 0, it?.reviewsPerfect ?: 0, it?.lessons ?: 0) }
            val days = (DAYS - 1 downTo 0).map { day(today.minusDays(it.toLong())) }
            val last30 = (0 until 30).map { day(today.minusDays(it.toLong())) }

            var streak = 0
            var cursor = if ((byDate[today]?.reviews ?: 0) > 0) today else today.minusDays(1)
            while ((byDate[cursor]?.reviews ?: 0) > 0) { streak++; cursor = cursor.minusDays(1) }

            val recentReviews = days.sumOf { it.reviews }
            val recentPerfect = if (recentReviews == 0) null else (100.0 * days.sumOf { it.perfect } / recentReviews).roundToInt()

            val inReview = assignments.filter { DashboardCalculator.isInReview(it) && it.availableAt != null }
            val dueNow = inReview.count { it.availableAt!! <= now.toEpochMilli() }
            val upcoming = (0L until 7L).map { offset ->
                val d = today.plusDays(offset)
                val from = maxOf(d.atStartOfDay(zone).toInstant().toEpochMilli(), now.toEpochMilli() + 1)
                val to = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                d to inReview.count { it.availableAt!! in from until to }
            }

            val learned = started.map { it.subjectId }.toSet()
            val weakest = statistics
                .filter { it.subjectId in learned && (it.meaningIncorrect + it.readingIncorrect) > 0 }
                .sortedWith(compareBy({ it.percentageCorrect }, { -(it.meaningIncorrect + it.readingIncorrect) }, { it.subjectId }))
                .mapNotNull { st ->
                    val s = subjectById[st.subjectId] ?: return@mapNotNull null
                    val chars = s.characters ?: return@mapNotNull null
                    WeakSubject(s.id, chars, s.meanings.firstOrNull { it.primary }?.meaning ?: s.meanings.firstOrNull()?.meaning ?: "", s.type, st.percentageCorrect)
                }
                .take(WEAKEST)

            return ProgressStats(
                level, srs, meaning, reading, days,
                reviewsThisWeek = days.takeLast(7).sumOf { it.reviews },
                reviewsLast30Days = last30.sumOf { it.reviews },
                lessonsLast30Days = last30.sumOf { it.lessons },
                streak = streak,
                recentPerfect = recentPerfect,
                dueNow = dueNow,
                upcoming = upcoming,
                weakest = weakest,
            )
        }
    }
}
