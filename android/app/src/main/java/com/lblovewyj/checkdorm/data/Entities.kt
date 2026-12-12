package com.lblovewyj.checkdorm.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "members")
data class Member(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val weeklyTarget: Int = 3,
    val consecutiveWorkDays: Int = 0,
    val active: Boolean = true,
    val groupName: String = "男生组",
    val buildingId: Long? = null
)

@Entity(tableName = "buildings")
data class Building(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val totalFloors: Int,
    val firstCheckFloor: Int = 2,
    val lastCheckFloor: Int,
    val peoplePerFloor: Int = 2,
    val enabled: Boolean = true,
    val groupName: String = "男生组"
)

@Entity(tableName = "leave_periods")
data class LeavePeriod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberId: Long,
    val startDate: String,
    val endDate: String,
    val note: String = ""
)

@Entity(tableName = "assignments")
data class Assignment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val memberId: Long,
    val memberName: String,
    val buildingName: String,
    val floor: Int,
    val status: String = "已安排"
)

@Entity(tableName = "rest_records")
data class RestRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val memberId: Long,
    val memberName: String,
    val sourceGroup: String
)

@Entity(tableName = "rest_cycles")
data class RestCycle(@PrimaryKey val date: String)

/** Marks every generated date, including dates that had no available assignment slots. */
@Entity(tableName = "schedule_days")
data class ScheduleDay(
    @PrimaryKey val date: String,
    val generatedAtEpochMillis: Long,
    val selectedBuildingIds: String
)


/** Immutable audit trail for every generate, re-draw, leave cancellation and undo operation. */
@Entity(tableName = "schedule_operation_logs")
data class ScheduleOperationLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val operatedAtEpochMillis: Long,
    val operation: String,
    val detail: String
)


/** Auditable personnel lifecycle and organization changes. */
@Entity(tableName = "member_change_logs")
data class MemberChangeLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val memberId: Long,
    val memberName: String,
    val changedAtEpochMillis: Long,
    val effectiveDate: String,
    val changeType: String,
    val beforeValue: String = "",
    val afterValue: String = "",
    val note: String = ""
)
