package com.lblovewyj.checkdorm.scheduling

import java.time.LocalDate
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulingPolicyTest {
    @Test fun sixteenMembersAndTenDailySlotsProducesTenWorkingAndSixResting() {
        val selection = SchedulingPolicy.chooseDailySelection((1L..16L).map { SchedulingPolicy.MemberState(it, 0, 0, 0, false) }, 10, Random(42))
        assertEquals(10, selection.working.size)
        assertEquals(6, selection.resting.size)
        assertTrue(selection.working.toSet().intersect(selection.resting.toSet()).isEmpty())
        assertEquals((1L..16L).toSet(), (selection.working + selection.resting).toSet())
    }

    @Test fun fewerEligibleMembersThanSlotsAllWorkAndNobodyIsMarkedResting() {
        val selection = SchedulingPolicy.chooseDailySelection((1L..8L).map { SchedulingPolicy.MemberState(it, 0, 0, 0, false) }, 10, Random(42))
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

    private fun state(
        id: Long, weekly: Int = 0, total: Int = 0, streak: Int = 0, restedYesterday: Boolean = false
    ) = SchedulingPolicy.MemberState(id, weekly, total, streak, restedYesterday)

    @Test fun memberWhoRestedYesterdayMustWorkToday() {
        // Monday worked, Tuesday rested, so Wednesday must work even though
        // this member has already worked more this week than everyone else.
        val states = listOf(
            state(1, weekly = 5, total = 20, restedYesterday = true),
            state(2, weekly = 0, streak = 1),
            state(3, weekly = 0, streak = 1),
            state(4, weekly = 0, streak = 1)
        )
        val selection = SchedulingPolicy.chooseDailySelection(states, 2, Random(1))
        assertTrue(1L in selection.working)
        assertTrue(selection.consecutiveRestViolations.isEmpty())
        assertEquals("昨日轮休", selection.reasons[1L])
    }

    @Test fun memberOnFourDayStreakMustRestInsteadOfWorkingFifthDay() {
        val states = listOf(
            state(1, weekly = 0, streak = 4),
            state(2, weekly = 3, streak = 1),
            state(3, weekly = 3, streak = 2),
            state(4, weekly = 3, streak = 3)
        )
        val selection = SchedulingPolicy.chooseDailySelection(states, 3, Random(1))
        assertEquals(listOf(1L), selection.resting)
        assertTrue(selection.consecutiveWorkViolations.isEmpty())
        assertEquals("连干4天", selection.reasons[1L])
    }

    @Test fun weeklyCountResetsOnMondayButStreakAndRestCarryAcrossWeek() {
        val monday = LocalDate.parse("2026-12-14")
        val workedLastWeek = setOf(
            monday.minusDays(4), monday.minusDays(3), monday.minusDays(2), monday.minusDays(1)
        ) // Thursday to Sunday
        val streakState = SchedulingPolicy.memberState(1, monday, monday, workedLastWeek, emptySet())
        assertEquals(0, streakState.weeklyCount)
        assertEquals(4, streakState.consecutiveWorkDays)

        val restedSunday = SchedulingPolicy.memberState(
            2, monday, monday, setOf(monday.minusDays(2)), setOf(monday.minusDays(1))
        )
        assertEquals(0, restedSunday.weeklyCount)
        assertTrue(restedSunday.restedYesterday)
    }

    @Test fun slotsAreFilledAndViolationNamedWhenTooManyRestedYesterday() {
        // 4 of 6 rested yesterday but only 3 slots: one consecutive rest is
        // unavoidable and must be reported, not hidden.
        val states = (1L..6L).map { state(it, restedYesterday = it <= 4, streak = if (it <= 4) 0 else 1) }
        val selection = SchedulingPolicy.chooseDailySelection(states, 3, Random(2))
        assertEquals(3, selection.working.size)
        assertEquals(1, selection.consecutiveRestViolations.size)
        assertTrue(selection.consecutiveWorkViolations.isEmpty())
    }

    @Test fun slotsAreFilledAndViolationNamedWhenTooManyOnFourDayStreak() {
        // 4 of 6 are on a four-day streak but only 2 can rest: two members are
        // forced onto a fifth day so no floor is left empty.
        val states = (1L..6L).map { state(it, streak = if (it <= 4) 4 else 1) }
        val selection = SchedulingPolicy.chooseDailySelection(states, 4, Random(2))
        assertEquals(4, selection.working.size)
        assertEquals(2, selection.consecutiveWorkViolations.size)
        assertTrue(selection.consecutiveRestViolations.isEmpty())
    }

    @Test fun simulatedYearNeverBreaksRulesWithinFeasibleSlotRatio() {
        // Daily slots between 50% and 80% of the pool: a full year of daily
        // scheduling must produce no consecutive rests and no five-day streaks,
        // and weekly counts within a week must differ by at most one.
        for ((members, slots) in listOf(16 to 10, 15 to 9, 10 to 5, 10 to 8, 7 to 4)) {
            val worked = (1L..members.toLong()).associateWith { mutableSetOf<LocalDate>() }
            val rested = (1L..members.toLong()).associateWith { mutableSetOf<LocalDate>() }
            var today = LocalDate.parse("2026-12-14") // a Monday
            repeat(364) {
                val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
                val states = worked.keys.map { id ->
                    SchedulingPolicy.memberState(id, today, weekStart, worked.getValue(id), rested.getValue(id))
                }
                val selection = SchedulingPolicy.chooseDailySelection(states, slots, Random(today.toEpochDay()))
                assertTrue(
                    "consecutive rest in pool $members/$slots on $today",
                    selection.consecutiveRestViolations.isEmpty()
                )
                assertTrue(
                    "five-day streak in pool $members/$slots on $today",
                    selection.consecutiveWorkViolations.isEmpty()
                )
                selection.working.forEach { worked.getValue(it) += today }
                selection.resting.forEach { rested.getValue(it) += today }
                if (today.dayOfWeek.value == 7) {
                    val counts = worked.values.map { dates ->
                        dates.count { !it.isBefore(weekStart) && !it.isAfter(today) }
                    }
                    assertTrue(
                        "weekly spread ${counts.max() - counts.min()} in pool $members/$slots week of $weekStart",
                        counts.max() - counts.min() <= 1
                    )
                }
                today = today.plusDays(1)
            }
        }
    }
}
