package com.lblovewyj.checkdorm.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface AppDao {
    @Query("SELECT * FROM members ORDER BY name") fun members(): Flow<List<Member>>
    @Query("SELECT * FROM members") suspend fun allMembers(): List<Member>
    @Query("SELECT * FROM buildings") suspend fun allBuildings(): List<Building>
    @Query("SELECT * FROM leave_periods") suspend fun allLeaves(): List<LeavePeriod>
    @Query("SELECT * FROM assignments") suspend fun allAssignments(): List<Assignment>
    @Query("SELECT * FROM rest_records") suspend fun allRests(): List<RestRecord>
    @Query("SELECT * FROM rest_cycles") suspend fun allRestCycles(): List<RestCycle>
    @Query("SELECT * FROM schedule_days") suspend fun allScheduleDays(): List<ScheduleDay>
    @Query("SELECT * FROM schedule_days ORDER BY date DESC") fun scheduleDays(): Flow<List<ScheduleDay>>
    @Query("SELECT * FROM schedule_operation_logs ORDER BY operatedAtEpochMillis DESC") fun operationLogs(): Flow<List<ScheduleOperationLog>>
    @Query("SELECT * FROM schedule_operation_logs") suspend fun allOperationLogs(): List<ScheduleOperationLog>
    @Query("SELECT * FROM member_change_logs ORDER BY changedAtEpochMillis DESC") fun memberChangeLogs(): Flow<List<MemberChangeLog>>
    @Query("SELECT * FROM member_change_logs") suspend fun allMemberChangeLogs(): List<MemberChangeLog>
    @Insert suspend fun addMemberChangeLog(log: MemberChangeLog)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMemberChangeLogsForRestore(items: List<MemberChangeLog>)
    @Query("DELETE FROM member_change_logs") suspend fun clearMemberChangeLogsForRestore()
    @Insert suspend fun addOperationLog(log: ScheduleOperationLog)
    @Insert suspend fun addOperationLogs(logs: List<ScheduleOperationLog>)
    @Query("SELECT MAX(date) FROM schedule_days") suspend fun latestScheduleDate(): String?
    @Query("SELECT COUNT(*) FROM assignments WHERE date > :date") suspend fun assignmentsAfter(date: String): Int
    @Query("SELECT EXISTS(SELECT 1 FROM schedule_days WHERE date > :date) OR EXISTS(SELECT 1 FROM assignments WHERE date > :date) OR EXISTS(SELECT 1 FROM rest_records WHERE date > :date) OR EXISTS(SELECT 1 FROM rest_cycles WHERE date > :date)") suspend fun hasScheduleDataAfter(date: String): Boolean
    @Query("SELECT name FROM members WHERE id = :memberId LIMIT 1") suspend fun memberName(memberId: Long): String?
    @Query("SELECT COUNT(*) FROM rest_records WHERE date > :date") suspend fun restsAfter(date: String): Int
    @Query("DELETE FROM assignments WHERE date = :date") suspend fun deleteAssignmentsOn(date: String)
    @Query("DELETE FROM rest_records WHERE date = :date") suspend fun deleteRestRecordsOn(date: String)
    @Query("DELETE FROM rest_cycles WHERE date = :date") suspend fun deleteRestCycleOn(date: String)
    @Query("DELETE FROM schedule_days WHERE date = :date") suspend fun deleteScheduleDayRecord(date: String)

    /** Only the newest generated day can be undone, so later scheduling decisions are never silently invalidated. */
    @Transaction
    suspend fun undoLatestScheduleDay(date: String) {
        require(latestScheduleDate() == date) { "只能撤销最近一次生成的日期。请先按日期从新到旧撤销后续排班。" }
        require(!hasScheduleDataAfter(date)) { "该日期之后已有排班或轮休记录，不能单独撤销。" }
        val removedAssignments = assignmentsOn(date).size
        val removedRests = restsOn(date).size
        deleteAssignmentsOn(date)
        deleteRestRecordsOn(date)
        deleteRestCycleOn(date)
        deleteScheduleDayRecord(date)
        refreshWorkDayCounters()
        addOperationLog(ScheduleOperationLog(date = date, operatedAtEpochMillis = System.currentTimeMillis(), operation = "撤销排班", detail = "撤销 $removedAssignments 个任务、$removedRests 条轮休记录"))
    }
    @Query("DELETE FROM members") suspend fun clearMembersForRestore()
    @Query("DELETE FROM buildings") suspend fun clearBuildingsForRestore()
    @Query("DELETE FROM leave_periods") suspend fun clearLeavesForRestore()
    @Query("DELETE FROM assignments") suspend fun clearAssignmentsForRestore()
    @Query("DELETE FROM rest_records") suspend fun clearRestsForRestore()
    @Query("DELETE FROM rest_cycles") suspend fun clearRestCyclesForRestore()
    @Query("DELETE FROM schedule_days") suspend fun clearScheduleDaysForRestore()
    @Query("DELETE FROM schedule_operation_logs") suspend fun clearOperationLogsForRestore()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertMembersForRestore(items: List<Member>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBuildingsForRestore(items: List<Building>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertLeavesForRestore(items: List<LeavePeriod>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAssignmentsForRestore(items: List<Assignment>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRestsForRestore(items: List<RestRecord>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertRestCyclesForRestore(items: List<RestCycle>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertScheduleDaysForRestore(items: List<ScheduleDay>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertOperationLogsForRestore(items: List<ScheduleOperationLog>)
    @Query("SELECT * FROM members WHERE active = 1 ORDER BY name") suspend fun activeMembers(): List<Member>
    @Query("SELECT * FROM buildings WHERE enabled = 1 ORDER BY name") suspend fun allEnabledBuildings(): List<Building>
    @Insert suspend fun addMember(member: Member): Long
    @Update suspend fun updateMember(member: Member)
    @Delete suspend fun deleteMember(member: Member)
    @Query("UPDATE members SET active = :active WHERE id = :id") suspend fun setMemberActive(id: Long, active: Boolean)
    @Query("UPDATE assignments SET status = '因人员退部取消' WHERE memberId = :memberId AND date >= :effectiveDate AND status = '已安排'") suspend fun cancelFutureAssignmentsForMember(memberId: Long, effectiveDate: String): Int
    @Query("SELECT id FROM assignments WHERE memberId = :memberId AND date >= :effectiveDate AND status = '已安排'") suspend fun futureAssignmentIdsForMember(memberId: Long, effectiveDate: String): List<Long>
    @Query("UPDATE assignments SET status = '已安排' WHERE id IN (:ids)") suspend fun restoreAssignmentsByIds(ids: List<Long>)
    @Query("SELECT EXISTS(SELECT 1 FROM assignments WHERE memberId = :memberId) OR EXISTS(SELECT 1 FROM rest_records WHERE memberId = :memberId) OR EXISTS(SELECT 1 FROM leave_periods WHERE memberId = :memberId)") suspend fun memberHasHistory(memberId: Long): Boolean

    @Query("SELECT * FROM buildings WHERE enabled = 1 ORDER BY name") fun buildings(): Flow<List<Building>>
    @Query("SELECT * FROM buildings WHERE enabled = 1 ORDER BY name") suspend fun activeBuildings(): List<Building>
    @Query("SELECT EXISTS(SELECT 1 FROM assignments WHERE buildingName = :name)") suspend fun buildingHasHistory(name: String): Boolean
    @Insert suspend fun addBuilding(building: Building): Long
    @Update suspend fun updateBuilding(building: Building)
    @Delete suspend fun deleteBuilding(building: Building)

    @Query("SELECT * FROM leave_periods ORDER BY startDate DESC") fun leaves(): Flow<List<LeavePeriod>>
    @Insert suspend fun addLeave(leave: LeavePeriod): Long
    @Delete suspend fun deleteLeave(leave: LeavePeriod)

    /** Revoke only the leave record. Previously cancelled assignments stay cancelled. */
    @Transaction
    suspend fun revokeLeaveAndAudit(leave: LeavePeriod) {
        val personName = memberName(leave.memberId) ?: "已停用或不存在的成员"
        deleteLeave(leave)
        addOperationLog(ScheduleOperationLog(
            date = leave.startDate,
            operatedAtEpochMillis = System.currentTimeMillis(),
            operation = "撤销请假",
            detail = "$personName：${leave.startDate} 至 ${leave.endDate}；仅撤销请假记录，不自动恢复已取消任务，请人工检查受影响日期。"
        ))
    }
    @Query("SELECT * FROM leave_periods WHERE memberId = :memberId AND startDate <= :endDate AND endDate >= :startDate LIMIT 1") suspend fun overlappingLeave(memberId: Long, startDate: String, endDate: String): LeavePeriod?
    @Query("SELECT * FROM leave_periods WHERE memberId = :memberId AND startDate <= :date AND endDate >= :date") suspend fun leaveFor(memberId: Long, date: String): List<LeavePeriod>

    /** Register leave and cancel already-generated tasks only on dates covered by that leave. */
    @Transaction
    suspend fun addLeaveAndCancelTasks(leave: LeavePeriod): Int {
        addLeave(leave)
        val personName = memberName(leave.memberId) ?: "未知成员"
        addOperationLog(ScheduleOperationLog(
            date = leave.startDate,
            operatedAtEpochMillis = System.currentTimeMillis(),
            operation = "登记请假",
            detail = "$personName：${leave.startDate} 至 ${leave.endDate}；请假缺次不补排、不计欠账、不结转。"
        ))
        val affected = allAssignments().filter { it.memberId == leave.memberId && it.status == "已安排" && it.date >= leave.startDate && it.date <= leave.endDate }
        affected.groupBy { it.date }.forEach { (date, rows) ->
            cancelAssignmentsForMemberOn(date, leave.memberId)
            deleteRestRecordForMemberOn(date, leave.memberId)
            addOperationLog(ScheduleOperationLog(date = date, operatedAtEpochMillis = System.currentTimeMillis(), operation = "请假取消任务", detail = "成员 ${rows.first().memberName} 请假，取消 ${rows.size} 个任务，待管理员重新抽选"))
        }
        val affectedRestDates = allRests().filter { it.memberId == leave.memberId && it.date >= leave.startDate && it.date <= leave.endDate }
        affectedRestDates.forEach { rest ->
            deleteRestRecordForMemberOn(rest.date, leave.memberId)
            addOperationLog(ScheduleOperationLog(date = rest.date, operatedAtEpochMillis = System.currentTimeMillis(), operation = "请假修正轮休", detail = "请假不计为轮休，已取消该成员轮休记录"))
        }
        refreshWorkDayCounters()
        return affected.size
    }
    @Query("UPDATE assignments SET status = '因请假取消' WHERE date = :date AND memberId = :memberId AND status = '已安排'") suspend fun cancelAssignmentsForMemberOn(date: String, memberId: Long)
    @Query("DELETE FROM rest_records WHERE date = :date AND memberId = :memberId") suspend fun deleteRestRecordForMemberOn(date: String, memberId: Long)


    @Insert suspend fun addAssignments(items: List<Assignment>)
    @Update suspend fun updateAssignment(item: Assignment)
    @Query("SELECT * FROM assignments ORDER BY date DESC, buildingName, floor") fun assignments(): Flow<List<Assignment>>
    @Query("SELECT COUNT(*) FROM assignments WHERE memberId = :memberId AND date >= :weekStart AND date <= :weekEnd AND status = '已安排'") suspend fun weeklyCount(memberId: Long, weekStart: String, weekEnd: String): Int
    @Query("SELECT * FROM assignments WHERE date = :date") suspend fun assignmentsOn(date: String): List<Assignment>
    @Insert suspend fun addRestRecords(items: List<RestRecord>)
    @Query("SELECT * FROM rest_records ORDER BY date DESC") fun restRecords(): Flow<List<RestRecord>>
    @Query("SELECT * FROM rest_records WHERE date = :date") suspend fun restsOn(date: String): List<RestRecord>
    @Query("UPDATE members SET consecutiveWorkDays = 0 WHERE id = :id") suspend fun resetWorkDaysFor(id: Long)
    @Query("UPDATE members SET consecutiveWorkDays = consecutiveWorkDays + 1 WHERE id = :id") suspend fun incrementWorkDaysFor(id: Long)
    @Query("UPDATE members SET consecutiveWorkDays = :count WHERE id = :id") suspend fun setWorkDaysFor(id: Long, count: Int)

    /** Rebuild streak counters after undo/late leave edits from the surviving date history. */
    suspend fun refreshWorkDayCounters() {
        val members = allMembers()
        val worked = allAssignments().filter { it.status == "已安排" }.groupBy { it.memberId }.mapValues { (_, rows) -> rows.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.toSet() }
        val rested = allRests().groupBy { it.memberId }.mapValues { (_, rows) -> rows.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.toSet() }
        val anchor = latestScheduleDate()?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
        members.forEach { member ->
            var cursor = anchor
            var count = 0
            while (cursor in worked[member.id].orEmpty() && cursor !in rested[member.id].orEmpty()) {
                count++
                cursor = cursor.minusDays(1)
            }
            setWorkDaysFor(member.id, count)
        }
    }
    @Query("SELECT MAX(date) FROM rest_cycles") suspend fun lastRestCycleDate(): String?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addRestCycle(cycle: RestCycle)
    @Query("SELECT * FROM rest_cycles WHERE date = :date") suspend fun restCycleOn(date: String): RestCycle?
    @Query("SELECT MAX(date) FROM rest_cycles WHERE date < :date") suspend fun lastRestCycleBefore(date: String): String?
    @Query("SELECT * FROM schedule_days WHERE date = :date") suspend fun scheduleDayOn(date: String): ScheduleDay?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun addScheduleDay(day: ScheduleDay)
}

@Database(entities = [Member::class, Building::class, LeavePeriod::class, Assignment::class, RestRecord::class, RestCycle::class, ScheduleDay::class, ScheduleOperationLog::class, MemberChangeLog::class], version = 5, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS rest_cycles (date TEXT NOT NULL PRIMARY KEY)")
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS schedule_days (date TEXT NOT NULL PRIMARY KEY, generatedAtEpochMillis INTEGER NOT NULL, selectedBuildingIds TEXT NOT NULL)")
            }
        }
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS schedule_operation_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, date TEXT NOT NULL, operatedAtEpochMillis INTEGER NOT NULL, operation TEXT NOT NULL, detail TEXT NOT NULL)")
            }
        }
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE members ADD COLUMN groupName TEXT NOT NULL DEFAULT '男生组'")
                db.execSQL("ALTER TABLE members ADD COLUMN buildingId INTEGER")
                db.execSQL("ALTER TABLE buildings ADD COLUMN groupName TEXT NOT NULL DEFAULT '男生组'")
                db.execSQL("CREATE TABLE IF NOT EXISTS member_change_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, memberId INTEGER NOT NULL, memberName TEXT NOT NULL, changedAtEpochMillis INTEGER NOT NULL, effectiveDate TEXT NOT NULL, changeType TEXT NOT NULL, beforeValue TEXT NOT NULL, afterValue TEXT NOT NULL, note TEXT NOT NULL)")
            }
        }
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            INSTANCE ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "check_dorm.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { INSTANCE = it }
        }
    }
}
