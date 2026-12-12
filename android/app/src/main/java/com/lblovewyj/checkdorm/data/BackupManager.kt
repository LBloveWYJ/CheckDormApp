package com.lblovewyj.checkdorm.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Portable, versioned JSON backup. The file stays wherever the user chooses in Android's document picker. */
object BackupManager {
    private const val FORMAT = "check-dorm-backup"
    private const val VERSION = 4

    suspend fun export(context: Context, db: AppDatabase, uri: Uri) {
        val dao = db.dao()
        val root = JSONObject().apply {
            put("format", FORMAT)
            put("version", VERSION)
            put("members", JSONArray().apply { dao.allMembers().forEach { put(JSONObject().apply {
                put("id", it.id); put("name", it.name); put("weeklyTarget", it.weeklyTarget)
                put("consecutiveWorkDays", it.consecutiveWorkDays); put("active", it.active); put("groupName", it.groupName); if (it.buildingId != null) put("buildingId", it.buildingId)
            }) } })
            put("buildings", JSONArray().apply { dao.allBuildings().forEach { put(JSONObject().apply {
                put("id", it.id); put("name", it.name); put("totalFloors", it.totalFloors)
                put("firstCheckFloor", it.firstCheckFloor); put("lastCheckFloor", it.lastCheckFloor)
                put("peoplePerFloor", it.peoplePerFloor); put("enabled", it.enabled); put("groupName", it.groupName)
            }) } })
            put("leaves", JSONArray().apply { dao.allLeaves().forEach { put(JSONObject().apply {
                put("id", it.id); put("memberId", it.memberId); put("startDate", it.startDate)
                put("endDate", it.endDate); put("note", it.note)
            }) } })
            put("assignments", JSONArray().apply { dao.allAssignments().forEach { put(JSONObject().apply {
                put("id", it.id); put("date", it.date); put("memberId", it.memberId); put("memberName", it.memberName)
                put("buildingName", it.buildingName); put("floor", it.floor); put("status", it.status)
            }) } })
            put("rests", JSONArray().apply { dao.allRests().forEach { put(JSONObject().apply {
                put("id", it.id); put("date", it.date); put("memberId", it.memberId)
                put("memberName", it.memberName); put("sourceGroup", it.sourceGroup)
            }) } })
            put("restCycles", JSONArray().apply { dao.allRestCycles().forEach { put(it.date) } })
            put("scheduleDays", JSONArray().apply { dao.allScheduleDays().forEach { day -> put(JSONObject().apply {
                put("date", day.date); put("generatedAtEpochMillis", day.generatedAtEpochMillis)
                put("selectedBuildingIds", day.selectedBuildingIds)
            }) } })
            put("operationLogs", JSONArray().apply { dao.allOperationLogs().forEach { log -> put(JSONObject().apply {
                put("id", log.id); put("date", log.date); put("operatedAtEpochMillis", log.operatedAtEpochMillis)
                put("operation", log.operation); put("detail", log.detail)
            }) } })
            put("memberChangeLogs", JSONArray().apply { dao.allMemberChangeLogs().forEach { log -> put(JSONObject().apply {
                put("id", log.id); put("memberId", log.memberId); put("memberName", log.memberName)
                put("changedAtEpochMillis", log.changedAtEpochMillis); put("effectiveDate", log.effectiveDate)
                put("changeType", log.changeType); put("beforeValue", log.beforeValue); put("afterValue", log.afterValue); put("note", log.note)
            }) } })
        }
        context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(root.toString(2)) }
            ?: error("无法创建备份文件")
    }

    suspend fun restore(context: Context, db: AppDatabase, uri: Uri) {
        val raw = context.contentResolver.openInputStream(uri)?.use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= 20 * 1024 * 1024) { "备份文件过大，无法安全导入（上限 20 MB）。" }
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        } ?: error("无法读取备份文件")
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "这不是查寝排班助手的备份文件" }
        val backupVersion = root.optInt("version", -1)
        require(backupVersion in 1..VERSION) { "备份文件版本不受支持" }

        fun JSONArray.objects(block: (JSONObject) -> Unit) { for (i in 0 until length()) block(getJSONObject(i)) }
        val members = mutableListOf<Member>()
        val buildings = mutableListOf<Building>()
        val leaves = mutableListOf<LeavePeriod>()
        val assignments = mutableListOf<Assignment>()
        val rests = mutableListOf<RestRecord>()
        val cycles = mutableListOf<RestCycle>()
        val scheduleDays = mutableListOf<ScheduleDay>()
        val operationLogs = mutableListOf<ScheduleOperationLog>()
        val memberChangeLogs = mutableListOf<MemberChangeLog>()
        root.getJSONArray("members").objects { members += Member(it.getLong("id"), it.getString("name"), it.optInt("weeklyTarget", 3), it.optInt("consecutiveWorkDays", 0), it.optBoolean("active", true), it.optString("groupName", "男生组"), if (it.has("buildingId") && !it.isNull("buildingId")) it.getLong("buildingId") else null) }
        root.getJSONArray("buildings").objects { buildings += Building(it.getLong("id"), it.getString("name"), it.getInt("totalFloors"), it.getInt("firstCheckFloor"), it.getInt("lastCheckFloor"), it.getInt("peoplePerFloor"), it.optBoolean("enabled", true), it.optString("groupName", "男生组")) }
        root.getJSONArray("leaves").objects { leaves += LeavePeriod(it.getLong("id"), it.getLong("memberId"), it.getString("startDate"), it.getString("endDate"), it.optString("note", "")) }
        root.getJSONArray("assignments").objects { assignments += Assignment(it.getLong("id"), it.getString("date"), it.getLong("memberId"), it.getString("memberName"), it.getString("buildingName"), it.getInt("floor"), it.optString("status", "已安排")) }
        root.getJSONArray("rests").objects { rests += RestRecord(it.getLong("id"), it.getString("date"), it.getLong("memberId"), it.getString("memberName"), it.getString("sourceGroup")) }
        val restCycles = root.optJSONArray("restCycles") ?: JSONArray()
        for (i in 0 until restCycles.length()) cycles += RestCycle(restCycles.getString(i))
        val savedDays = root.optJSONArray("scheduleDays") ?: JSONArray()
        savedDays.objects { scheduleDays += ScheduleDay(
            it.getString("date"), it.optLong("generatedAtEpochMillis", 0L), it.optString("selectedBuildingIds", "")
        ) }
        val savedLogs = root.optJSONArray("operationLogs") ?: JSONArray()
        savedLogs.objects { operationLogs += ScheduleOperationLog(
            id = it.optLong("id", 0L), date = it.getString("date"),
            operatedAtEpochMillis = it.optLong("operatedAtEpochMillis", 0L),
            operation = it.optString("operation", "历史操作"), detail = it.optString("detail", "")
        ) }
        val savedMemberLogs = root.optJSONArray("memberChangeLogs") ?: JSONArray()
        savedMemberLogs.objects { memberChangeLogs += MemberChangeLog(
            id = it.optLong("id", 0L), memberId = it.getLong("memberId"), memberName = it.getString("memberName"),
            changedAtEpochMillis = it.optLong("changedAtEpochMillis", 0L), effectiveDate = it.optString("effectiveDate", LocalDate.now().toString()),
            changeType = it.optString("changeType", "历史变更"), beforeValue = it.optString("beforeValue", ""),
            afterValue = it.optString("afterValue", ""), note = it.optString("note", "")
        ) }

        // Validate the complete backup before touching the live database. A malformed or
        // hand-edited JSON file must never replace a user's existing local records.
        validateBackup(members, buildings, leaves, assignments, rests, cycles, scheduleDays, operationLogs, memberChangeLogs)

        db.withTransaction {
            val dao = db.dao()
            dao.clearAssignmentsForRestore()
            dao.clearRestsForRestore()
            dao.clearLeavesForRestore()
            dao.clearRestCyclesForRestore()
            dao.clearScheduleDaysForRestore()
            dao.clearOperationLogsForRestore()
            dao.clearMemberChangeLogsForRestore()
            dao.clearBuildingsForRestore()
            dao.clearMembersForRestore()
            dao.insertMembersForRestore(members)
            dao.insertBuildingsForRestore(buildings)
            dao.insertLeavesForRestore(leaves)
            dao.insertAssignmentsForRestore(assignments)
            dao.insertRestsForRestore(rests)
            dao.insertRestCyclesForRestore(cycles)
            if (scheduleDays.isNotEmpty()) dao.insertScheduleDaysForRestore(scheduleDays)
            if (operationLogs.isNotEmpty()) dao.insertOperationLogsForRestore(operationLogs)
            if (memberChangeLogs.isNotEmpty()) dao.insertMemberChangeLogsForRestore(memberChangeLogs)
        }
    }

    private fun validateBackup(
        members: List<Member>,
        buildings: List<Building>,
        leaves: List<LeavePeriod>,
        assignments: List<Assignment>,
        rests: List<RestRecord>,
        cycles: List<RestCycle>,
        scheduleDays: List<ScheduleDay>,
        operationLogs: List<ScheduleOperationLog>,
        memberChangeLogs: List<MemberChangeLog>
    ) {
        fun validDate(value: String, label: String) {
            try { LocalDate.parse(value) } catch (_: Exception) { error("$label 日期格式无效：$value") }
        }
        fun uniqueIds(ids: List<Long>, label: String) {
            require(ids.all { it > 0 } && ids.toSet().size == ids.size) { "$label 存在无效或重复编号。" }
        }
        uniqueIds(members.map { it.id }, "人员")
        uniqueIds(buildings.map { it.id }, "楼栋")
        uniqueIds(leaves.map { it.id }, "请假记录")
        uniqueIds(assignments.map { it.id }, "排班记录")
        uniqueIds(rests.map { it.id }, "轮休记录")
        if (operationLogs.isNotEmpty()) uniqueIds(operationLogs.map { it.id }, "操作历史")
        if (memberChangeLogs.isNotEmpty()) uniqueIds(memberChangeLogs.map { it.id }, "人员变更历史")

        require(members.all { it.name.isNotBlank() && it.weeklyTarget >= 0 && it.consecutiveWorkDays >= 0 && it.groupName.isNotBlank() }) {
            "人员资料包含空姓名、负数周目标或无效连续工作天数。"
        }
        require(buildings.all {
            it.name.isNotBlank() && it.groupName.isNotBlank() && it.totalFloors >= 1 && it.firstCheckFloor >= 1 &&
                it.firstCheckFloor <= it.lastCheckFloor && it.lastCheckFloor <= it.totalFloors && it.peoplePerFloor >= 1
        }) { "楼栋资料中的楼层范围或每层人数无效。" }

        val memberIds = members.map { it.id }.toSet()
        val buildingIds = buildings.map { it.id }.toSet()
        require(members.all { it.buildingId == null || it.buildingId in buildingIds }) { "人员归属了备份中不存在的楼栋。" }
        require(memberChangeLogs.all { it.memberId > 0 && it.memberName.isNotBlank() && it.changeType.isNotBlank() }) { "人员变更历史包含无效记录。" }
        require(leaves.all { it.memberId in memberIds }) { "请假记录引用了不存在的人员。" }
        leaves.forEach {
            validDate(it.startDate, "请假开始")
            validDate(it.endDate, "请假结束")
            require(it.startDate <= it.endDate) { "请假结束日期不能早于开始日期。" }
        }
        require(assignments.all { it.memberId in memberIds && it.memberName.isNotBlank() && it.buildingName.isNotBlank() && it.floor >= 1 }) {
            "排班记录包含无效人员、楼栋名称或楼层。"
        }
        assignments.forEach { validDate(it.date, "排班") }
        require(assignments.all { it.status in setOf("已安排", "因请假取消", "因人员退部取消") }) { "备份中存在未知的排班状态。" }
        require(assignments.filter { it.status == "已安排" }.groupBy { it.date to it.memberId }.values.all { it.size == 1 }) {
            "备份中存在同一天重复安排同一人员的有效任务。"
        }
        require(rests.all { it.memberId in memberIds && it.memberName.isNotBlank() }) { "轮休记录引用了不存在的人员。" }
        rests.forEach { validDate(it.date, "轮休") }
        require(rests.groupBy { it.date to it.memberId }.values.all { it.size == 1 }) { "备份中存在重复轮休记录。" }
        val assignedOnDate = assignments.filter { it.status == "已安排" }.map { it.date to it.memberId }.toSet()
        require(rests.none { (it.date to it.memberId) in assignedOnDate }) {
            "备份中存在同一天既被安排查寝又被安排轮休的人员。"
        }
        cycles.forEach { validDate(it.date, "轮休周期") }
        require(cycles.map { it.date }.toSet().size == cycles.size) { "备份中存在重复轮休周期日期。" }
        scheduleDays.forEach { validDate(it.date, "排班生成标记") }
        operationLogs.forEach { validDate(it.date, "操作历史") }
        require(operationLogs.all { it.operatedAtEpochMillis >= 0 && it.operation.isNotBlank() }) { "操作历史包含无效时间或操作名称。" }
        require(scheduleDays.map { it.date }.toSet().size == scheduleDays.size) { "备份中存在重复排班生成日期。" }
    }

}
