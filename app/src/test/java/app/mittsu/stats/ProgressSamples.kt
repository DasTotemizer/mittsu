package app.mittsu.stats

import app.mittsu.domain.model.SrsDistribution
import app.mittsu.domain.model.SrsGroup
import java.time.LocalDate

/** A realistic-looking Progress screen for tests and screenshots. */
object ProgressSamples {
    fun stats(today: LocalDate = LocalDate.of(2026, 11, 28)): ProgressStats {
        val reviews = listOf(0, 42, 55, 38, 0, 61, 70, 48, 52, 0, 44, 66, 58, 31)
        val days = reviews.mapIndexed { i, n -> DayActivity(today.minusDays((reviews.size - 1 - i).toLong()), n, (n * 0.78).toInt(), if (i % 4 == 1) 5 else 0) }
        return ProgressStats(
            level = LevelProgress(14, 26, 34),
            srs = SrsDistribution(mapOf(SrsGroup.APPRENTICE to 112, SrsGroup.GURU to 264, SrsGroup.MASTER to 301, SrsGroup.ENLIGHTENED to 418, SrsGroup.BURNED to 702)),
            meaningAccuracy = 91,
            readingAccuracy = 84,
            days = days,
            reviewsThisWeek = reviews.takeLast(7).sum(),
            reviewsLast30Days = 1240,
            lessonsLast30Days = 85,
            streak = 6,
            recentPerfect = 78,
            dueNow = 34,
            upcoming = (0L until 7L).map { today.plusDays(it) to listOf(46, 88, 72, 51, 64, 39, 57)[it.toInt()] },
            weakest = listOf(
                WeakSubject(1, "未", "Not yet", "kanji", 58),
                WeakSubject(2, "末", "End", "kanji", 61),
                WeakSubject(3, "札", "Bill", "kanji", 64),
                WeakSubject(4, "必要", "Necessary", "vocabulary", 67),
                WeakSubject(5, "辺", "Area", "kanji", 69),
            ),
        )
    }
}
