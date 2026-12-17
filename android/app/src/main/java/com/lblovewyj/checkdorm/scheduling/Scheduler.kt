package com.lblovewyj.checkdorm.scheduling

import androidx.room.withTransaction
import com.lblovewyj.checkdorm.data.*
import java.time.LocalDate

/**
 * Date-driven offline scheduler. Consecutive work days are derived from saved history,
 * not trusted from a mutable counter, so backdated generation cannot corrupt the streak.
 */
class Scheduler(private val db: AppDatabase) {
    data class Result(
        val assignments: List<Assignment>,
        val rested: List<RestRecord>,
        val warnings: List<String>
    )

    suspend fun generate(
        date: LocalDate,
        selectedBuildingIds: Set<Long>,
        weekStart: LocalDate,
        weekEnd: LocalDate,
        inspectionMode: Boolean = false
    ): Result = db.withTransaction {
        val dao = db.dao()
        val warnings = mutableListOf<String>()
        val dateText = date.toString()

        require(weekStart.dayOfWeek.value == 1 && weekEnd.dayOfWeek.value == 7 &&
            !date.isBefore(weekStart) && !date.isAfter(weekEnd)) {
            "排班日期必须位于周一至周日的当前统计周内。"
        }


        val allActiveMembers = dao.activeMembers()
        val allActiveBuildings = dao.activeBuildings()
        val buildings = allActiveBuildings.filter { it.id in selectedBuildingIds }
        if (buildings.isEmpty()) return@withTransaction Result(emptyList(), emptyList(), listOf("请先选择至少一栋楼。"))
        if (allActiveMembers.isEmpty()) return@withTransaction Result(emptyList(), emptyList(), listOf("请先添加启用状态的人员。"))

        val validBuildings = buildings.filter { b ->
            b.totalFloors >= 1 && b.firstCheckFloor >= 1 && b.lastCheckFloor <= b.totalFloors &&
                b.firstCheckFloor <= b.lastCheckFloor && b.peoplePerFloor >= 1
        }
        buildings.filterNot { it in validBuildings }.forEach { warnings += "${it.name} 的楼层设置无效，已跳过。" }
        if (validBuildings.isEmpty()) {
            return@withTransaction Result(emptyList(), emptyList(), warnings + "所选楼栋没有有效的检查楼层，请修改楼栋设置后重试。")
        }

        val inScopeMembers = if (inspectionMode) allActiveMembers else allActiveMembers.filter { member ->
            val building = validBuildings.firstOrNull { it.id == member.buildingId }
            building != null && building.groupName == member.groupName
        }
        val unassigned = allActiveMembers.count { member ->
            val building = allActiveBuildings.firstOrNull { it.id == member.buildingId }
            member.buildingId == null || building == null || building.groupName != member.groupName
        }
        if (!inspectionMode && unassigned > 0) warnings += unassigned.toString() + " 名成员未分配到有效楼栋，或人员组与楼栋组别不一致，已排除日常排班。请到「组织」页面完成归属。"
        if (inScopeMembers.isEmpty()) return@withTransaction Result(emptyList(), emptyList(), warnings + "当前模式下没有符合楼栋归属的人员，请先完善组织架构；大检查模式可跨楼栋调度。")

        // Re-drawing or inserting a backdated day would invalidate later streak/rest decisions.
        // Require users to undo later generated days first, newest to oldest.
        if (dao.hasScheduleDataAfter(dateText)) {
            return@withTransaction Result(
                emptyList(), emptyList(),
                listOf("该日期之后已有排班或轮休记录。为避免改变后续人员的连续工作天数和轮休结果，请先从记录页按日期从新到旧撤销后续排班，再重新抽选。")
            )
        }

        val oldAssignments = dao.assignmentsOn(dateText)
        val oldRests = dao.restsOn(dateText)
        val wasGenerated = dao.scheduleDayOn(dateText) != null || oldAssignments.isNotEmpty() ||
            oldRests.isNotEmpty() || dao.restCycleOn(dateText) != null
        if (wasGenerated) {
            // Re-draw is explicit and auditable. Remove only this date before recalculating,
            // so old assignments cannot bias weekly counts or consecutive-work calculations.
            dao.deleteAssignmentsOn(dateText)
            dao.deleteRestRecordsOn(dateText)
            dao.deleteRestCycleOn(dateText)
            dao.deleteScheduleDayRecord(dateText)
        }

        // A schedule-day marker is written even when no assignment can be made. This makes
        // empty-day generation idempotent as well as protecting normal days from double taps.
        val generationTime = System.currentTimeMillis()
        dao.addScheduleDay(ScheduleDay(
            date = dateText,
            generatedAtEpochMillis = generationTime,
            selectedBuildingIds = selectedBuildingIds.sorted().joinToString(",")
        ))

        // Daily rules: nobody rests two days in a row, nobody works five days in a
        // row (four is the cap). Weekly counts restart on Monday, but rest/work
        // streaks are read from full history so they carry across the week boundary.
        // Leave is neither work nor rest: it breaks a streak and never forces a
        // member back on duty the next day.
        val onLeave = inScopeMembers.filter { dao.leaveFor(it.id, dateText).isNotEmpty() }.map { it.id }.toSet()
        val eligible = inScopeMembers.filter { it.id !in onLeave }
        data class CheckSlot(val buildingId: Long, val buildingName: String, val groupName: String, val floor: Int)
        val slotsByBuilding: Map<Long, List<CheckSlot>> = validBuildings.associate { building ->
            building.id to (building.firstCheckFloor..building.lastCheckFloor).flatMap { floor ->
                List(building.peoplePerFloor) { CheckSlot(building.id, building.name, building.groupName, floor) }
            }
        }
        val slots = slotsByBuilding.values.flatten()

        // History before today only. A re-draw has already deleted today's rows
        // above, so yesterday's rest and the current streak are read cleanly.
        val workedDatesByMember = dao.allAssignments()
            .filter { it.status == "已安排" && it.date < dateText }
            .groupBy { it.memberId }
            .mapValues { (_, rows) -> rows.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.toSet() }
        val restedDatesByMember = dao.allRests()
            .filter { it.date < dateText }
            .groupBy { it.memberId }
            .mapValues { (_, rows) -> rows.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.toSet() }
        val stateById = eligible.associate { member ->
            member.id to SchedulingPolicy.memberState(
                member.id, date, weekStart,
                workedDatesByMember[member.id].orEmpty(),
                restedDatesByMember[member.id].orEmpty()
            )
        }
        val memberById = eligible.associateBy { it.id }

        val assignments = mutableListOf<Assignment>()
        val restedMembers = mutableListOf<Member>()
        val reasons = mutableMapOf<Long, String>()
        val consecutiveRestViolations = mutableListOf<Member>()
        val consecutiveWorkViolations = mutableListOf<Member>()

        // Selection runs per building in normal mode so a member who must work
        // today is guaranteed a slot in their own building, never stranded by a
        // group-wide draw. Inspection mode may pool everyone across buildings.
        fun applySelection(pool: List<Member>, poolSlots: List<CheckSlot>) {
            if (pool.isEmpty()) return
            val selection = SchedulingPolicy.chooseDailySelection(
                pool.mapNotNull { stateById[it.id] }, poolSlots.size
            )
            reasons += selection.reasons
            consecutiveRestViolations += selection.consecutiveRestViolations.mapNotNull { memberById[it] }
            consecutiveWorkViolations += selection.consecutiveWorkViolations.mapNotNull { memberById[it] }
            poolSlots.shuffled().zip(selection.working).forEach { (slot, memberId) ->
                val member = memberById.getValue(memberId)
                assignments += Assignment(
                    date = dateText, memberId = member.id, memberName = member.name,
                    buildingName = slot.buildingName, floor = slot.floor
                )
            }
            restedMembers += selection.resting.mapNotNull { memberById[it] }
        }
        if (inspectionMode) {
            applySelection(eligible, slots)
        } else {
            validBuildings.forEach { building ->
                applySelection(
                    eligible.filter { it.buildingId == building.id && it.groupName == building.groupName },
                    slotsByBuilding[building.id].orEmpty()
                )
            }
        }

        if (assignments.isNotEmpty()) dao.addAssignments(assignments)
        val assignedIds = assignments.map { it.memberId }.toSet()
        val rested = restedMembers.map { member ->
            val reason = reasons[member.id]
            val suffix = if (reason != null && reason != "轮休") "（$reason）" else ""
            RestRecord(
                date = dateText, memberId = member.id, memberName = member.name,
                sourceGroup = member.groupName + " · 当日轮休" + suffix
            )
        }
        val restIds = rested.map { it.memberId }.toSet()
        dao.addRestCycle(RestCycle(dateText))
        if (rested.isNotEmpty()) dao.addRestRecords(rested)

        // Keep the displayed streak counter in step with the real history.
        inScopeMembers.forEach { member ->
            when {
                member.id in assignedIds ->
                    dao.setWorkDaysFor(member.id, (stateById[member.id]?.consecutiveWorkDays ?: 0) + 1)
                member.id in restIds || member.id in onLeave -> dao.resetWorkDaysFor(member.id)
            }
        }

        // Explain the rule-driven choices, and name any rule that could not be kept.
        val yesterdayRestedWorking = eligible.filter {
            it.id in assignedIds && stateById[it.id]?.restedYesterday == true
        }
        if (yesterdayRestedWorking.isNotEmpty()) {
            warnings += "昨日轮休、今日上岗：" + yesterdayRestedWorking.joinToString("、") { it.name }
        }
        val longStreakResting = restedMembers.filter {
            (stateById[it.id]?.consecutiveWorkDays ?: 0) >= SchedulingPolicy.MAX_CONSECUTIVE_WORK_DAYS
        }
        if (longStreakResting.isNotEmpty()) {
            warnings += "连干${SchedulingPolicy.MAX_CONSECUTIVE_WORK_DAYS}天、今日轮休：" +
                longStreakResting.joinToString("、") { it.name }
        }
        consecutiveWorkViolations.forEach { member ->
            val streak = stateById[member.id]?.consecutiveWorkDays ?: SchedulingPolicy.MAX_CONSECUTIVE_WORK_DAYS
            warnings += "⚠ 冲突：${member.name} 已连干${streak}天，今天为保楼层不空岗被迫连干${streak + 1}天。"
        }
        consecutiveRestViolations.forEach { member ->
            warnings += "⚠ 冲突：${member.name} 昨天已轮休，今天名额不足被迫连休。"
        }
        if (consecutiveWorkViolations.isNotEmpty() || consecutiveRestViolations.isNotEmpty()) {
            warnings += "每栋楼每天上岗人数占本楼人数50%～80%时，不连休和不连干5天才能同时满足；请假或名额比例超出这个范围就会出现上面的冲突。"
        }
        if (assignments.size < slots.size) {
            warnings += "已按楼栋归属生成 " + assignments.size + "/" + slots.size + " 个任务；不会跨楼栋串派，请检查人员归属和可用人数。"
        }
        if (onLeave.isNotEmpty()) warnings += "有 ${onLeave.size} 人请假，已自动排除；请假期间未完成的次数不补排、不计欠账。"

        dao.addOperationLog(ScheduleOperationLog(
            date = dateText,
            operatedAtEpochMillis = generationTime,
            operation = if (wasGenerated) "重新抽选" else "生成排班",
            detail = (if (inspectionMode) "大检查" else "日常查寝") + "：生成 " + assignments.size + " 个任务、轮休 " + rested.size + " 人；楼栋ID=" + selectedBuildingIds.sorted().joinToString(",") 
        ))

        if (assignments.isEmpty()) warnings += "没有生成楼层任务，请检查楼层配置和可用人员。"
        Result(assignments, rested, warnings)
    }
}
