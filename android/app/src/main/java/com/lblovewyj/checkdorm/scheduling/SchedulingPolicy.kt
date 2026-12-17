package com.lblovewyj.checkdorm.scheduling

import java.time.LocalDate
import kotlin.random.Random

/** Pure scheduling rules kept separate from Room so the important edge cases can be unit-tested. */
internal object SchedulingPolicy {
    data class WeeklyProgress(val memberId: Long, val completed: Int, val target: Int)
    data class RestPools(val twoOrMoreDays: List<Long>, val exactlyOneDay: List<Long>)

    /**
     * Everything the daily choice needs to know about one member.
     *
     * [weeklyCount] counts worked days in the current Monday-start week only, so it
     * resets every Monday. [consecutiveWorkDays] and [restedYesterday] deliberately
     * look across the week boundary: resting on Sunday still counts as resting
     * yesterday on Monday, and working Thursday to Sunday is still a four-day streak.
     */
    data class MemberState(
        val memberId: Long,
        val weeklyCount: Int,
        val totalCount: Int,
        val consecutiveWorkDays: Int,
        val restedYesterday: Boolean
    )

    data class DailySelection(
        val working: List<Long>,
        val resting: List<Long>,
        /** Members forced to rest a second day in a row because slots ran out. */
        val consecutiveRestViolations: List<Long> = emptyList(),
        /** Members forced to work a fifth (or later) day in a row to fill slots. */
        val consecutiveWorkViolations: List<Long> = emptyList(),
        /** Short human-readable reason per member, for the generation result. */
        val reasons: Map<Long, String> = emptyMap()
    )

    /** Nobody works more than this many days in a row; the next day is a rest day. */
    const val MAX_CONSECUTIVE_WORK_DAYS = 4

    /** Build a [MemberState] from saved history. Dates on/after [date] are ignored. */
    fun memberState(
        memberId: Long,
        date: LocalDate,
        weekStart: LocalDate,
        workedDates: Set<LocalDate>,
        restedDates: Set<LocalDate>
    ): MemberState {
        val pastWorked = workedDates.filter { it.isBefore(date) }.toSet()
        val yesterday = date.minusDays(1)
        return MemberState(
            memberId = memberId,
            weeklyCount = pastWorked.count { !it.isBefore(weekStart) },
            totalCount = pastWorked.size,
            consecutiveWorkDays = consecutiveWorkDaysBefore(date, pastWorked, restedDates),
            restedYesterday = yesterday in restedDates && yesterday !in pastWorked
        )
    }

    /**
     * Choose who works today.
     *
     * Hard rules, in priority order:
     * 1. Fill every task slot if enough eligible members exist (no empty floors).
     * 2. Nobody works a fifth day in a row: a member on a four-day streak rests.
     * 3. Nobody rests two days in a row: a member who rested yesterday works.
     *
     * Remaining places go to whoever has worked least this week (then the shortest
     * current streak, then the lowest all-time count), so rest days land on the
     * members who have worked most. When the pool size makes rules 2 and 3
     * impossible to keep together (daily slots below half or above 80% of the
     * pool), the broken rule is reported in the result instead of hidden.
     */
    fun chooseDailySelection(
        states: List<MemberState>,
        taskSlots: Int,
        random: Random = Random.Default
    ): DailySelection {
        require(taskSlots >= 0)
        val unique = states.distinctBy { it.memberId }
        if (unique.isEmpty()) return DailySelection(emptyList(), emptyList())

        val tieBreak = unique.associate { it.memberId to random.nextDouble() }
        fun category(state: MemberState): Int = when {
            state.consecutiveWorkDays >= MAX_CONSECUTIVE_WORK_DAYS -> 2 // must rest, last resort for work
            state.restedYesterday -> 0 // must work
            else -> 1
        }

        val ordered = unique.sortedWith(
            compareBy<MemberState> { category(it) }
                .thenBy { it.weeklyCount }
                .thenBy { it.consecutiveWorkDays }
                .thenBy { it.totalCount }
                .thenBy { tieBreak.getValue(it.memberId) }
        )
        val workingStates = ordered.take(minOf(taskSlots, ordered.size))
        val workingIds = workingStates.map { it.memberId }.toSet()
        val restingStates = unique.filter { it.memberId !in workingIds }

        val reasons = buildMap {
            workingStates.forEach { state ->
                put(
                    state.memberId, when {
                        state.consecutiveWorkDays >= MAX_CONSECUTIVE_WORK_DAYS ->
                            "冲突顶岗·连干${state.consecutiveWorkDays + 1}天"
                        state.restedYesterday -> "昨日轮休"
                        else -> "本周${state.weeklyCount}次"
                    }
                )
            }
            restingStates.forEach { state ->
                put(
                    state.memberId, when {
                        state.consecutiveWorkDays >= MAX_CONSECUTIVE_WORK_DAYS ->
                            "连干${state.consecutiveWorkDays}天"
                        state.restedYesterday -> "冲突连休"
                        else -> "轮休"
                    }
                )
            }
        }

        return DailySelection(
            working = workingStates.map { it.memberId },
            resting = restingStates.map { it.memberId },
            consecutiveRestViolations = restingStates
                .filter { it.restedYesterday && it.consecutiveWorkDays < MAX_CONSECUTIVE_WORK_DAYS }
                .map { it.memberId },
            consecutiveWorkViolations = workingStates
                .filter { it.consecutiveWorkDays >= MAX_CONSECUTIVE_WORK_DAYS }
                .map { it.memberId },
            reasons = reasons
        )
    }

    /** Backwards-compatible entry point with no history: a plain random draw. */
    fun chooseDailySelection(memberIds: List<Long>, taskSlots: Int, random: Random = Random.Default): DailySelection {
        return chooseDailySelection(
            memberIds.distinct().map { MemberState(it, 0, 0, 0, false) },
            taskSlots,
            random
        )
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
