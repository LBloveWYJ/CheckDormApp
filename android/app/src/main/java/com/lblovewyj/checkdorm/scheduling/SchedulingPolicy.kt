package com.lblovewyj.checkdorm.scheduling

import java.time.LocalDate
import kotlin.random.Random

/** Pure scheduling rules kept separate from Room so the important edge cases can be unit-tested. */
internal object SchedulingPolicy {
    data class WeeklyProgress(val memberId: Long, val completed: Int, val target: Int)
    data class RestPools(val twoOrMoreDays: List<Long>, val exactlyOneDay: List<Long>)
    data class DailySelection(val working: List<Long>, val resting: List<Long>)

    /** Select exactly the available task slots at random; every other eligible member rests. */
    fun chooseDailySelection(memberIds: List<Long>, taskSlots: Int, random: Random = Random.Default): DailySelection {
        require(taskSlots >= 0)
        val shuffled = memberIds.distinct().shuffled(random)
        val working = shuffled.take(taskSlots)
        return DailySelection(working, shuffled.drop(working.size))
    }

    /**
     * Prioritize the lowest proportion of the member's weekly target completed.
     * Members with no target or an already-met target are excluded. Randomization is
     * limited to equal progress ratios, so it never overrides the fairness ordering.
     */
    fun rankByWeeklyProgress(
        candidates: List<WeeklyProgress>,
        random: Random = Random.Default
    ): List<Long> {
        return candidates
            .filter { it.target > 0 && it.completed < it.target }
            .shuffled(random)
            .sortedBy { it.completed.toDouble() / it.target.toDouble() }
            .map { it.memberId }
    }

    /** The two rest pools are independent: unused places in either pool are never transferred. */
    fun chooseRestPools(
        streaks: Map<Long, Int>,
        random: Random = Random.Default
    ): RestPools {
        val twoOrMore = streaks.filterValues { it >= 2 }.keys.shuffled(random).take(5)
        val exactlyOne = streaks.filterValues { it == 1 }.keys.shuffled(random).take(1)
        return RestPools(twoOrMoreDays = twoOrMore, exactlyOneDay = exactlyOne)
    }

    /** Count consecutive calendar days with an assignment immediately before [date]. */
    fun consecutiveWorkDaysBefore(
        date: LocalDate,
        workedDates: Set<LocalDate>,
        restedDates: Set<LocalDate>
    ): Int {
        var cursor = date.minusDays(1)
        var streak = 0
        while (cursor in workedDates && cursor !in restedDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }
}
