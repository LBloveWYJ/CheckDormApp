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

        // 每天只执行一轮抽选：按楼层配置确定查寝名额，随机抽出对应人数；
        // 当天其余未请假的成员全部轮休。16 人、10 个楼层名额时即为 10 查寝 + 6 轮休。
        val onLeave = inScopeMembers.filter { dao.leaveFor(it.id, dateText).isNotEmpty() }.map { it.id }.toSet()
        val eligible = inScopeMembers.filter { it.id !in onLeave }
        data class CheckSlot(val buildingId: Long, val buildingName: String, val groupName: String, val floor: Int)
val slots = validBuildings.flatMap { building ->
    (building.firstCheckFloor..building.lastCheckFloor).flatMap { floor ->
        List(building.peoplePerFloor) { CheckSlot(building.id, building.name, building.groupName, floor) }
    }
}.shuffled()

        val selectedMembers = mutableListOf<Member>()
val restedMembers = mutableListOf<Member>()
if (inspectionMode) {
    val selection = SchedulingPolicy.chooseDailySelection(eligible.map { it.id }, slots.size)
    val memberById = eligible.associateBy { it.id }
    selectedMembers += selection.working.mapNotNull { memberById[it] }
    restedMembers += selection.resting.mapNotNull { memberById[it] }
} else {
    eligible.groupBy { it.groupName }.forEach { (groupName, groupMembers) ->
        val groupSlotCount = slots.count { it.groupName == groupName }
        if (groupSlotCount > 0) {
            val selection = SchedulingPolicy.chooseDailySelection(groupMembers.map { it.id }, groupSlotCount)
            val memberById = groupMembers.associateBy { it.id }
            selectedMembers += selection.working.mapNotNull { memberById[it] }
            restedMembers += selection.resting.mapNotNull { memberById[it] }
        }
    }
}
val remaining = selectedMembers.toMutableList()
val assignments = mutableListOf<Assignment>()
if (inspectionMode) {
    selectedMembers.shuffled().zip(slots).forEach { (member, slot) ->
        assignments += Assignment(date = dateText, memberId = member.id, memberName = member.name, buildingName = slot.buildingName, floor = slot.floor)
    }
} else {
    slots.forEach { slot ->
        val index = remaining.indexOfFirst { it.buildingId == slot.buildingId && it.groupName == slot.groupName }
        if (index >= 0) {
            val member = remaining.removeAt(index)
            assignments += Assignment(date = dateText, memberId = member.id, memberName = member.name, buildingName = slot.buildingName, floor = slot.floor)
        }
    }
}
if (assignments.isNotEmpty()) dao.addAssignments(assignments)
val assignedIds = assignments.map { it.memberId }.toSet()
val rested = restedMembers.map { member ->
    RestRecord(date = dateText, memberId = member.id, memberName = member.name, sourceGroup = member.groupName + " · 当日轮休")
}
val restIds = rested.map { it.memberId }.toSet()
dao.addRestCycle(RestCycle(dateText))
if (rested.isNotEmpty()) dao.addRestRecords(rested)

        // 连续工作天数不再参与抽选，只保留兼容旧数据的展示计数。
        inScopeMembers.forEach { member ->
    if (member.id in assignedIds) dao.setWorkDaysFor(member.id, 1)
    else if (member.id in restIds) dao.resetWorkDaysFor(member.id)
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
