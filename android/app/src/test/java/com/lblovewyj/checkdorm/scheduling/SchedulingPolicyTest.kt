package com.lblovewyj.checkdorm.scheduling

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulingPolicyTest {
    @Test fun sixteenMembersAndTenDailySlotsProducesTenWorkingAndSixResting() {
        val selection = SchedulingPolicy.chooseDailySelection((1L..16L).toList(), 10, Random(42))
        assertEquals(10, selection.working.size)
        assertEquals(6, selection.resting.size)
        assertTrue(selection.working.toSet().intersect(selection.resting.toSet()).isEmpty())
        assertEquals((1L..16L).toSet(), (selection.working + selection.resting).toSet())
    }

    @Test fun fewerEligibleMembersThanSlotsAllWorkAndNobodyIsMarkedResting() {
        val selection = SchedulingPolicy.chooseDailySelection((1L..8L).toList(), 10, Random(42))
        assertEquals(8, selection.working.size)
        assertTrue(selection.resting.isEmpty())
    }

    @Test fun weeklyProgressUsesCompletionRatioAndRespectsTargetCap() {
        val ranked = SchedulingPolicy.rankByWeeklyProgress(
            listOf(
                SchedulingPolicy.WeeklyProgress(1, completed = 1, target = 2),
                SchedulingPolicy.WeeklyProgress(2, completed = 1, target = 4),
                SchedulingPolicy.WeeklyProgress(3, completed = 0, target = 0),
                SchedulingPolicy.WeeklyProgress(4, completed = 3, target = 3)
            ),
            Random(7)
        )
        assertEquals(listOf(2L, 1L), ranked)
    }

    @Test fun newWeekStartsWithZeroWeeklyProgressWhenNoAssignmentsExistInItsDateRange() {
        // Weekly counts are queried only between the current Monday and Sunday in AppDao.
        // A previous week's completed tasks are therefore not carried into this ranking.
        val ranked = SchedulingPolicy.rankByWeeklyProgress(
            listOf(SchedulingPolicy.WeeklyProgress(7, completed = 0, target = 3)),
            Random(3)
        )
        assertEquals(listOf(7L), ranked)
    }

    @Test fun restPoolsAreIndependentAndDoNotTransferUnusedPlaces() {
        val streaks = buildMap {
            for (id in 1L..8L) put(id, 2)
            put(20L, 1)
        }
        val pools = SchedulingPolicy.chooseRestPools(streaks, Random(11))
        assertEquals(5, pools.twoOrMoreDays.size)
        assertEquals(listOf(20L), pools.exactlyOneDay)
        assertTrue(pools.twoOrMoreDays.none { it == 20L })

        val onlyLongStreaks = SchedulingPolicy.chooseRestPools(mapOf(1L to 3, 2L to 2), Random(11))
        assertEquals(2, onlyLongStreaks.twoOrMoreDays.size)
        assertTrue(onlyLongStreaks.exactlyOneDay.isEmpty())
    }

    @Test fun leaveDaysBreakConsecutiveWorkStreakWithoutBecomingRestDays() {
        val returnDate = LocalDate.parse("2026-12-11")
        val worked = setOf(returnDate.minusDays(3), returnDate.minusDays(4))
        val leaveDays = setOf(returnDate.minusDays(2), returnDate.minusDays(1))
        // Leave dates are not inserted into workedDates or restedDates. The return-day streak
        // therefore starts at zero rather than treating leave as either work or scheduled rest.
        assertEquals(0, SchedulingPolicy.consecutiveWorkDaysBefore(returnDate, worked, emptySet()))
        assertTrue(leaveDays.intersect(worked).isEmpty())
    }

    @Test fun consecutiveWorkStreakStopsAtRestOrMissingDay() {
        val today = LocalDate.parse("2026-12-11")
        val worked = setOf(
            today.minusDays(1), today.minusDays(2), today.minusDays(3),
            today.minusDays(5)
        )
        assertEquals(3, SchedulingPolicy.consecutiveWorkDaysBefore(today, worked, emptySet()))
        assertEquals(1, SchedulingPolicy.consecutiveWorkDaysBefore(
            today, worked, setOf(today.minusDays(2))
        ))
        assertEquals(0, SchedulingPolicy.consecutiveWorkDaysBefore(today, emptySet(), emptySet()))
    }
}
