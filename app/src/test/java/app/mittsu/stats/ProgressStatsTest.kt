package app.mittsu.stats

import app.mittsu.database.DailyLogEntity
import app.mittsu.database.ReviewStatisticEntity
import app.mittsu.domain.model.SrsGroup
import app.mittsu.reviews.ReviewTestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ProgressStatsTest {
    private val now = Instant.parse("2026-11-28T12:00:00Z")
    private val today = LocalDate.of(2026, 11, 28)
    private val hour = 3_600_000L

    private fun stat(subjectId: Long, mc: Int, mi: Int, rc: Int, ri: Int) =
        ReviewStatisticEntity(subjectId, subjectId, "kanji", mc, mi, rc, ri, (100 * (mc + rc) / (mc + mi + rc + ri)), hidden = false)

    @Test fun levelProgressCountsPassedKanjiOnTheCurrentLevel() {
        // kanji(id, n) has level 1 + n % 5: n = 0, 5, 10, 15 are level 1.
        val subjects = listOf(0, 5, 10, 15, 1).map { ReviewTestData.kanji(100L + it, it) }
        val assignments = listOf(
            ReviewTestData.assignment(1, 100, null, stage = 5).copy(passedAt = 1),
            ReviewTestData.assignment(2, 105, null, stage = 5).copy(passedAt = 1),
            ReviewTestData.assignment(3, 110, null, stage = 2),
            ReviewTestData.assignment(4, 101, null, stage = 6).copy(passedAt = 1), // level 2
        )
        val s = ProgressStats.compute(1, subjects, assignments, emptyList(), emptyList(), now, ZoneOffset.UTC)
        val lvl = s.level!!
        assertEquals(2, lvl.kanjiPassed)
        assertEquals(4, lvl.kanjiTotal)
        assertEquals(4, lvl.needed) // ceil(3.6)
        assertEquals(2, lvl.remaining)
        assertEquals(1, s.srs.count(SrsGroup.APPRENTICE))
        assertEquals(3, s.srs.count(SrsGroup.GURU))
    }

    @Test fun historyStreakAndTotalsComeFromTheLog() {
        val log = listOf(
            DailyLogEntity(today.toString(), reviews = 10, reviewsPerfect = 8, lessons = 5),
            DailyLogEntity(today.minusDays(1).toString(), reviews = 20, reviewsPerfect = 12),
            DailyLogEntity(today.minusDays(2).toString(), reviews = 10, reviewsPerfect = 10),
            DailyLogEntity(today.minusDays(4).toString(), reviews = 40, reviewsPerfect = 30),
            DailyLogEntity(today.minusDays(20).toString(), reviews = 100, lessons = 10),
        )
        val s = ProgressStats.compute(null, emptyList(), emptyList(), emptyList(), log, now, ZoneOffset.UTC)
        assertEquals(ProgressStats.DAYS, s.days.size)
        assertEquals(today, s.days.last().date)
        assertEquals(10, s.days.last().reviews)
        assertEquals(0, s.days[s.days.size - 4].reviews) // 3 days ago, filled in
        assertEquals(3, s.streak)
        assertEquals(80, s.reviewsThisWeek)
        assertEquals(180, s.reviewsLast30Days)
        assertEquals(15, s.lessonsLast30Days)
        assertEquals(75, s.recentPerfect) // 60 of 80
    }

    @Test fun streakSurvivesUntilTheEndOfTodayButNotAMissedDay() {
        val yesterdayOnly = listOf(DailyLogEntity(today.minusDays(1).toString(), reviews = 3))
        assertEquals(1, ProgressStats.compute(null, emptyList(), emptyList(), emptyList(), yesterdayOnly, now, ZoneOffset.UTC).streak)
        val twoDaysAgo = listOf(DailyLogEntity(today.minusDays(2).toString(), reviews = 3))
        assertEquals(0, ProgressStats.compute(null, emptyList(), emptyList(), emptyList(), twoDaysAgo, now, ZoneOffset.UTC).streak)
        assertNull(ProgressStats.compute(null, emptyList(), emptyList(), emptyList(), emptyList(), now, ZoneOffset.UTC).recentPerfect)
    }

    @Test fun accuracyByQuestionTypeAndWeakestSubjects() {
        val subjects = (1..4).map { ReviewTestData.kanji(it.toLong(), it) }
        val assignments = (1..4).map { ReviewTestData.assignment(1000L + it, it.toLong(), null) }
        val stats = listOf(stat(1, 9, 1, 5, 5), stat(2, 10, 0, 10, 0), stat(3, 5, 5, 6, 4), stat(4, 8, 2, 7, 3))
        val s = ProgressStats.compute(null, subjects, assignments, stats, emptyList(), now, ZoneOffset.UTC)
        assertEquals(80, s.meaningAccuracy) // 32 of 40
        assertEquals(70, s.readingAccuracy) // 28 of 40
        assertEquals(listOf(3L, 1L, 4L), s.weakest.map { it.subjectId }) // never-missed subject 2 left out
        assertEquals("Word 3", s.weakest.first().meaning)
    }

    @Test fun upcomingSplitsTheNextWeekByDay() {
        val subjects = (1..5).map { ReviewTestData.kanji(it.toLong(), it) }
        val t = now.toEpochMilli()
        val assignments = listOf(
            ReviewTestData.assignment(1, 1, t - hour), // due now
            ReviewTestData.assignment(2, 2, t + hour), // later today
            ReviewTestData.assignment(3, 3, t + 13 * hour), // tomorrow
            ReviewTestData.assignment(4, 4, t + 14 * hour, stage = 9), // burned: never due
            ReviewTestData.assignment(5, 5, t + 30 * 24 * hour),
        )
        val s = ProgressStats.compute(null, subjects, assignments, emptyList(), emptyList(), now, ZoneOffset.UTC)
        assertEquals(1, s.dueNow)
        assertEquals(7, s.upcoming.size)
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 0), s.upcoming.map { it.second })
        assertTrue(!s.isEmpty)
    }
}
