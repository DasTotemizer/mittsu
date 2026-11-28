package app.mittsu.holiday

import app.mittsu.domain.model.ReviewManagementMode
import app.mittsu.domain.model.ReviewPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class HolidayPlanTest {
    private val start = LocalDate.of(2026, 12, 20)
    private val plan = HolidayPlan.of(start, start.plusDays(9), keepWarm = 5)

    @Test fun statusBeforeDuringAndAfter() {
        assertEquals(HolidayStatus.Planned(3), plan.status(start.minusDays(3)))
        assertEquals(HolidayStatus.Away(day = 1, length = 10, daysLeft = 9), plan.status(start))
        assertEquals(HolidayStatus.Away(day = 10, length = 10, daysLeft = 0), plan.status(start.plusDays(9)))
        assertEquals(HolidayStatus.Back(1), plan.status(start.plusDays(10)))
        assertTrue(plan.isAway(start.plusDays(4)))
        assertFalse(plan.isAway(start.minusDays(1)))
    }

    @Test fun encodesAndDecodes() {
        assertEquals(plan, HolidayPlan.decode(plan.encode()))
        assertNull(HolidayPlan.decode("not json"))
        assertNull(HolidayPlan.decode("""{"start":"2026-13-40","end":"2026-12-01"}"""))
    }

    @Test fun refusesAnEndBeforeTheStart() {
        val failed = runCatching { HolidayPlan.of(start, start.minusDays(1)) }
        assertTrue(failed.isFailure)
        assertEquals(1, HolidayPlan.of(start, start).length)
    }

    @Test fun forecastCountsWhatComesDueBeforeTheEnd() {
        assertEquals(2, HolidayForecast.reviewsDueBy(listOf(10, 20, 30), 25))
    }

    @Test fun holidayOverridesTheReviewPlanOnlyWhileAway() {
        val away = ReviewPlan.compute(ReviewManagementMode.DAILY_BALANCE, 50, 0, 400, 30, start.plusDays(2), holiday = plan)
        assertTrue(away.onHoliday)
        assertEquals(5, away.todayGoal)
        assertEquals(3, away.holidayDay)
        assertEquals(10, away.holidayLength)
        assertFalse(away.suggestRecovery)
        assertTrue(away.pauseLessons)

        val noGoal = ReviewPlan.compute(ReviewManagementMode.DAILY_BALANCE, 50, 0, 400, 30, start, holiday = plan.copy(keepWarm = 0))
        assertNull(noGoal.todayGoal)

        val before = ReviewPlan.compute(ReviewManagementMode.DAILY_BALANCE, 50, 0, 400, 30, start.minusDays(1), holiday = plan)
        assertFalse(before.onHoliday)
        assertEquals(50, before.todayGoal)
    }
}
