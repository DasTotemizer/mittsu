package app.mittsu.domain

import app.mittsu.domain.model.DayCount
import app.mittsu.domain.model.ReviewManagementMode.DAILY_BALANCE
import app.mittsu.domain.model.ReviewManagementMode.GENTLE_RECOVERY
import app.mittsu.domain.model.ReviewManagementMode.STANDARD
import app.mittsu.domain.model.ReviewPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReviewPlanTest {
    private val today = LocalDate.of(2026, 11, 28)

    @Test fun standardHasNoGoal() {
        val p = ReviewPlan.compute(STANDARD, 50, 10, 80, 40, today)
        assertNull(p.todayGoal)
        assertEquals(80, p.remainingToday)
        assertFalse(p.pauseLessons)
    }

    @Test fun dailyBalanceEstimatesWhenTheBacklogClears() {
        // 300 due, 50 a day, 20 arriving a day: shrinks by 30 a day after today's 50.
        val p = ReviewPlan.compute(DAILY_BALANCE, 50, 0, 300, 20, today)
        assertEquals(50, p.todayGoal)
        assertEquals(1 + 9, p.daysToClear) // ceil(250 / 30) = 9 more days
        assertTrue(p.pauseLessons)
        assertTrue(p.suggestRecovery) // 300 > max(150, 150)
    }

    @Test fun dailyBalanceClearsTodayWhenSmall() {
        val p = ReviewPlan.compute(DAILY_BALANCE, 50, 10, 30, 60, today)
        assertEquals(0, p.daysToClear)
        assertFalse(p.pauseLessons)
        assertFalse(p.suggestRecovery)
    }

    @Test fun targetBelowArrivalsNeverClears() {
        assertNull(ReviewPlan.compute(DAILY_BALANCE, 20, 0, 200, 40, today).daysToClear)
    }

    @Test fun gentleRecoveryRampsUpWithActiveDays() {
        val start = today.minusDays(4)
        val history = listOf(
            DayCount(start, 25), DayCount(start.plusDays(1), 0), DayCount(start.plusDays(2), 30), DayCount(start.plusDays(3), 31),
            DayCount(today, 5), // today doesn't count towards the ramp
        )
        val p = ReviewPlan.compute(GENTLE_RECOVERY, 50, 5, 400, 20, today, start, history)
        assertEquals(25 + 3 * ReviewPlan.RECOVERY_STEP, p.todayGoal)
        assertEquals(5, p.recoveryDay)
        assertTrue(p.prioritiseApprentice)
        assertTrue(p.pauseLessons)
        assertFalse(p.suggestRecovery)
    }

    @Test fun gentleRecoveryNeverExceedsTheTargetOrGoesBelowTen() {
        assertEquals(50, ReviewPlan.recoveryGoal(50, 100))
        assertEquals(10, ReviewPlan.recoveryGoal(10, 0))
        assertEquals(25, ReviewPlan.recoveryGoal(50, 0))
        assertEquals(1, ReviewPlan.compute(GENTLE_RECOVERY, 50, 0, 10, 0, today, null).recoveryDay)
    }
}
