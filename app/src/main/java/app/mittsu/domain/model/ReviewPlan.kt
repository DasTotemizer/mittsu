package app.mittsu.domain.model

import java.time.LocalDate
import kotlin.math.ceil

/** Reviews done in Mittsu on one day (from the local daily log). */
data class DayCount(val date: LocalDate, val reviews: Int, val lessons: Int = 0)

/**
 * Today's workload under the chosen review mode. Pure, so every rule is unit tested.
 *
 * - **Standard**: no target; everything due is shown, like WaniKani.
 * - **Daily Balance**: a fixed daily target, oldest reviews first. Shows how long a backlog takes
 *   to clear at that pace, and suggests holding off lessons while the backlog is over two days' work.
 * - **Gentle Recovery**: starts at half the target and adds [RECOVERY_STEP] for every day you've
 *   reviewed since starting, up to the full target. Apprentice items come first, because they are
 *   the ones closest to being forgotten, and lessons are paused (as advice) until caught up.
 *
 * - **Holiday Mode** (planned in Mittsu) overrides all three while away: no goal, or a small
 *   keep-warm goal, and no suggestions.
 *
 * None of this changes WaniKani's schedule: it only decides what Mittsu suggests for today.
 */
data class ReviewPlan(
    val mode: ReviewManagementMode,
    /** Today's goal, or null in Standard mode. */
    val todayGoal: Int?,
    val completedToday: Int,
    val backlog: Int,
    /** Days until the current backlog is cleared at this pace; 0 = today; null = it won't shrink. */
    val daysToClear: Int?,
    /** Mittsu suggests finishing reviews before new lessons. Advice only: lessons stay available. */
    val pauseLessons: Boolean,
    /** The backlog is big enough that Gentle Recovery would help. */
    val suggestRecovery: Boolean,
    /** Gentle Recovery: day number since it was switched on (1 = first day). */
    val recoveryDay: Int? = null,
    /** Holiday Mode (planned in Mittsu) is on today. */
    val onHoliday: Boolean = false,
    val holidayDay: Int? = null,
    val holidayLength: Int? = null,
) {
    val remainingToday: Int get() = todayGoal?.let { (it - completedToday).coerceAtLeast(0) } ?: backlog
    val goalReached: Boolean get() = todayGoal != null && completedToday >= todayGoal
    val prioritiseApprentice: Boolean get() = mode == ReviewManagementMode.GENTLE_RECOVERY

    companion object {
        const val RECOVERY_STEP = 5
        const val MIN_GOAL = 10

        fun compute(
            mode: ReviewManagementMode,
            dailyTarget: Int,
            completedToday: Int,
            dueNow: Int,
            dueNext24h: Int,
            today: LocalDate,
            recoveryStartedOn: LocalDate? = null,
            history: List<DayCount> = emptyList(),
            holiday: app.mittsu.holiday.HolidayPlan? = null,
        ): ReviewPlan {
            val away = holiday?.status(today) as? app.mittsu.holiday.HolidayStatus.Away
            if (away != null) {
                // Away: no goal (or a small keep-warm one), no nudges, lessons best left alone.
                return ReviewPlan(
                    mode, holiday.keepWarm.takeIf { it > 0 }, completedToday, dueNow, null,
                    pauseLessons = true, suggestRecovery = false,
                    onHoliday = true, holidayDay = away.day, holidayLength = away.length,
                )
            }
            val suggestRecovery = mode != ReviewManagementMode.GENTLE_RECOVERY && dueNow > maxOf(3 * dailyTarget, 150)
            return when (mode) {
                ReviewManagementMode.STANDARD -> ReviewPlan(mode, null, completedToday, dueNow, if (dueNow == 0) 0 else null, false, suggestRecovery)
                ReviewManagementMode.DAILY_BALANCE -> ReviewPlan(
                    mode, dailyTarget, completedToday, dueNow,
                    daysToClear(dueNow, (dailyTarget - completedToday).coerceAtLeast(0), dailyTarget, dueNext24h),
                    pauseLessons = dueNow > 2 * dailyTarget,
                    suggestRecovery = suggestRecovery,
                )
                ReviewManagementMode.GENTLE_RECOVERY -> {
                    val start = recoveryStartedOn ?: today
                    val activeDays = history.count { it.date >= start && it.date < today && it.reviews > 0 }
                    val goal = recoveryGoal(dailyTarget, activeDays)
                    ReviewPlan(
                        mode, goal, completedToday, dueNow,
                        daysToClear(dueNow, (goal - completedToday).coerceAtLeast(0), goal, dueNext24h),
                        pauseLessons = dueNow > goal,
                        suggestRecovery = false,
                        recoveryDay = (java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt() + 1).coerceAtLeast(1),
                    )
                }
            }
        }

        fun recoveryGoal(dailyTarget: Int, activeDays: Int): Int =
            minOf(dailyTarget, maxOf(MIN_GOAL, ceil(dailyTarget / 2.0).toInt()) + RECOVERY_STEP * activeDays)

        /**
         * Rough estimate: the backlog shrinks by (goal - reviews arriving per day) each day.
         * Uses the next 24 hours of WaniKani's schedule as the arrival rate.
         */
        fun daysToClear(backlog: Int, leftToday: Int, goal: Int, arrivingPerDay: Int): Int? {
            if (backlog <= leftToday) return 0
            val shrink = goal - arrivingPerDay
            if (shrink <= 0) return null
            return 1 + ceil((backlog - leftToday).toDouble() / shrink).toInt()
        }
    }
}
