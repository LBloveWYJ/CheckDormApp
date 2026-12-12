package com.lblovewyj.checkdorm
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveableStateHolder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lblovewyj.checkdorm.data.*
import com.lblovewyj.checkdorm.scheduling.Scheduler
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.ZoneOffset
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Tune
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp


internal val AppleBlue = Color(0xFF007AFF)
internal val AppleBackground = Color(0xFFF2F2F7)
internal val AppleSecondary = Color(0xFF8E8E93)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = AppDatabase.get(this).dao()
        setContent { CheckDormTheme { CheckDormApp(dao) } }
    }
}

@Composable
private fun CheckDormTheme(content: @Composable () -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(primary = Color(0xFF0A84FF))
    else lightColorScheme(primary = AppleBlue, background = AppleBackground, surface = Color.White)
    MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckDormApp(dao: AppDao) {
    val members by dao.members().collectAsStateWithLifecycle(emptyList())
    val buildings by dao.buildings().collectAsStateWithLifecycle(emptyList())
    val assignments by dao.assignments().collectAsStateWithLifecycle(emptyList())
    val leaves by dao.leaves().collectAsStateWithLifecycle(emptyList())
    val rests by dao.restRecords().collectAsStateWithLifecycle(emptyList())
    val scheduleDays by dao.scheduleDays().collectAsStateWithLifecycle(emptyList())
    val operationLogs by dao.operationLogs().collectAsStateWithLifecycle(emptyList())
    val memberChangeLogs by dao.memberChangeLogs().collectAsStateWithLifecycle(emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var memberName by rememberSaveable { mutableStateOf("") }
    var weeklyTarget by rememberSaveable { mutableStateOf("3") }
    var buildingName by rememberSaveable { mutableStateOf("") }
    var floors by rememberSaveable { mutableStateOf("6") }
    var firstFloor by rememberSaveable { mutableStateOf("2") }
    var lastFloor by rememberSaveable { mutableStateOf("6") }
    var perFloor by rememberSaveable { mutableStateOf("2") }
    var leaveMemberId by rememberSaveable { mutableStateOf("") }
    var leaveStart by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var leaveEnd by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var message by remember { mutableStateOf("") }
    var confirmRestore by remember { mutableStateOf(false) }
    var selectedBuildingIds by rememberSaveable(stateSaver = listSaver<Set<Long>, Long>(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf<Set<Long>>(emptySet()) }
    var inspectionMode by rememberSaveable { mutableStateOf(false) }
    var buildingsInitialized by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching { BackupManager.export(context, AppDatabase.get(context), uri) }
                .onSuccess { context.getSharedPreferences("checkdorm_prefs", android.content.Context.MODE_PRIVATE).edit().putLong("last_backup_millis", System.currentTimeMillis()).apply(); message = "备份成功，文件已保存到你选择的位置。" }
                .onFailure { message = "备份失败：${it.message ?: "未知错误"}" }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { BackupManager.restore(context, AppDatabase.get(context), uri) }
                .onSuccess { message = "恢复成功，当前本地数据已替换为备份中的数据。" }
                .onFailure { message = "恢复失败，原数据未被替换：${it.message ?: "文件无效"}" }
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val memberNames = members.associate { it.id to it.name }
                val csv = buildString {
                    append("\uFEFF")
                    appendLine("日期,楼栋,楼层,人员,状态")
                    assignments.sortedWith(compareBy({ it.date }, { it.buildingName }, { it.floor })).forEach { a ->
                        appendLine("${a.date},${a.buildingName},${a.floor},${memberNames[a.memberId] ?: a.memberName},${a.status}")
                    }
                }
                context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                    ?: error("无法打开文件")
            }.onSuccess { message = "排班表已导出为 CSV，可用 Excel 打开。" }
                .onFailure { message = "导出失败：${it.message ?: "未知错误"}" }
        }
    }
    val today = LocalDate.now()
    val todayAssignments = assignments.filter { it.date == today.toString() && it.status == "已安排" }
    val todayRests = rests.filter { it.date == today.toString() }
    val weekStart = today.with(DayOfWeek.MONDAY)
    val weekEnd = today.with(DayOfWeek.SUNDAY)

    LaunchedEffect(buildings) {
        if (!buildingsInitialized && buildings.isNotEmpty()) {
            selectedBuildingIds = buildings.map { it.id }.toSet()
            buildingsInitialized = true
        } else {
            selectedBuildingIds = selectedBuildingIds.intersect(buildings.map { it.id }.toSet())
        }
    }

    val tabStateHolder = rememberSaveableStateHolder()

    BackHandler(enabled = tab != 0) { tab = 0 }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.background)))) {
        // Soft colour glows behind the glass cards (ColorOS-style ambience).
        Box(Modifier.size(340.dp).offset(x = (-90).dp, y = (-70).dp).blur(90.dp).background(AppleBlue.copy(alpha = 0.20f), CircleShape))
        Box(Modifier.size(300.dp).align(Alignment.TopEnd).offset(x = 110.dp, y = 130.dp).blur(100.dp).background(Color(0xFFAF52DE).copy(alpha = 0.14f), CircleShape))
        Box(Modifier.size(280.dp).align(Alignment.BottomStart).offset(x = (-80).dp, y = 90.dp).blur(100.dp).background(Color(0xFF34C759).copy(alpha = 0.12f), CircleShape))
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("查寝排班助手", fontWeight = FontWeight.SemiBold)
                        Text("本地排班 · 无需联网", style = MaterialTheme.typography.labelSmall, color = AppleSecondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.55f)),
                actions = { TextButton(onClick = { tab = 7 }) { Text("批量管理") } }
            )
        },
        bottomBar = {
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
                tonalElevation = 0.dp,
                modifier = Modifier.clip(RoundedCornerShape(30.dp))
            ) {
                val labels = listOf("首页", "人员", "楼栋", "组织", "请假", "记录", "统计")
                val icons = listOf(Icons.Default.Home, Icons.Default.PeopleAlt, Icons.Default.Apartment, Icons.Default.PeopleAlt, Icons.Default.EventBusy, Icons.Default.History, Icons.Default.BarChart)
                labels.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(icons[i], contentDescription = label, modifier = Modifier.size(22.dp)) },
                        label = { Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = AppleBlue, selectedTextColor = AppleBlue, indicatorColor = Color(0x1A007AFF))
                    )
                }
            }
            }
        }
    ) { padding ->
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(spring()) + slideInHorizontally(spring()) { it / 14 }) togetherWith
                    (fadeOut(spring()) + slideOutHorizontally(spring()) { -it / 14 })
            },
            label = "tabTransition"
        ) { currentTab ->
        tabStateHolder.SaveableStateProvider(key = currentTab) {
        when (currentTab) {
            0 -> HomeScreen(
                modifier = Modifier.padding(padding), members = members, buildings = buildings,
                todayAssignments = todayAssignments, todayRests = todayRests, message = message,
                selectedBuildingIds = selectedBuildingIds,
                onToggleBuilding = { id -> selectedBuildingIds = if (id in selectedBuildingIds) selectedBuildingIds - id else selectedBuildingIds + id },
                inspectionMode = inspectionMode, onInspectionMode = { inspectionMode = it },
                onGenerate = {
                    scope.launch {
                        val ids = selectedBuildingIds
                        val result = Scheduler(AppDatabase.get(context)).generate(today, ids, weekStart, weekEnd, inspectionMode)
                        message = buildString {
                            append("已生成 ${result.assignments.size} 个楼层任务，轮休 ${result.rested.size} 人。")
                            if (result.warnings.isNotEmpty()) append("\n" + result.warnings.joinToString("\n"))
                        }
                    }
                }
            )
            1 -> MembersScreen(
                modifier = Modifier.padding(padding), members = members, assignments = assignments, rests = rests, leaves = leaves,
                name = memberName, onName = { memberName = it },
                target = weeklyTarget, onTarget = { weeklyTarget = it.filter(Char::isDigit) },
                onAdd = {
                    val n = memberName.trim()
                    if (n.isNotEmpty()) scope.launch {
                        val id = dao.addMember(Member(name = n, weeklyTarget = weeklyTarget.toIntOrNull()?.coerceAtLeast(0) ?: 3))
                        dao.addMemberChangeLog(MemberChangeLog(memberId = id, memberName = n, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "新成员加入", afterValue = "男生组 / 未分配楼栋", note = "请到组织架构页面设置人员组和所属楼栋。"))
                        memberName = ""
                    }
                }, onBulkAdd = { people -> scope.launch {
            people.forEach { (personName, target) ->
                val newId = dao.addMember(Member(name = personName, weeklyTarget = target))
                dao.addMemberChangeLog(MemberChangeLog(memberId = newId, memberName = personName, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "新成员加入", afterValue = "男生组 / 未分配楼栋", note = "请到组织架构页面设置人员组和所属楼栋。"))
            }
            message = "已批量添加 ${people.size} 名成员，请在组织架构中设置人员组和所属楼栋。"
        } },
        onDelete = { m -> scope.launch {
                    val hasHistory = dao.memberHasHistory(m.id)
                    dao.setMemberActive(m.id, false)
                    val affectedFuture = dao.cancelFutureAssignmentsForMember(m.id, LocalDate.now().toString())
                    dao.addMemberChangeLog(MemberChangeLog(memberId = m.id, memberName = m.name, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "成员退部", beforeValue = "在用", afterValue = "停用", note = "保留全部历史排班、轮休和请假记录；已标记 $affectedFuture 个生效日期之后的任务取消，需管理员重新安排。"))
                    message = "${m.name} 已停用，保留历史记录；已取消 $affectedFuture 个未来任务，请检查并重新安排空缺。"
                } },
                onHardDelete = { m -> scope.launch {
          if (dao.memberHasHistory(m.id)) {
              message = "${m.name} 已有排班、轮休或请假记录，不能直接删除，请使用停用。"
          } else {
              dao.deleteMember(m)
              dao.addMemberChangeLog(MemberChangeLog(memberId = m.id, memberName = m.name, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "误添加删除", beforeValue = "成员档案", afterValue = "已删除", note = "该成员无查寝、轮休或请假历史，已从成员名单移除。"))
              message = "${m.name} 已从成员名单删除。"
          }
      } },
                onReactivate = { m -> scope.launch { dao.setMemberActive(m.id, true); dao.addMemberChangeLog(MemberChangeLog(memberId = m.id, memberName = m.name, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "成员重新加入", beforeValue = "停用", afterValue = "在用", note = "恢复参与生效日期之后的排班。")) } },
                onUpdateMember = { m, name, target -> scope.launch { dao.updateMember(m.copy(name = name, weeklyTarget = target)); if (m.name != name || m.weeklyTarget != target) dao.addMemberChangeLog(MemberChangeLog(memberId = m.id, memberName = name, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "人员资料调整", beforeValue = "${m.name} / 周目标${m.weeklyTarget}", afterValue = "$name / 周目标$target", note = "不修改历史排班中的姓名快照。")) } }
            )
            2 -> BuildingsScreen(
                modifier = Modifier.padding(padding), buildings = buildings, name = buildingName, onName = { buildingName = it },
                floors = floors, onFloors = { floors = it.filter(Char::isDigit) },
                first = firstFloor, onFirst = { firstFloor = it.filter(Char::isDigit) },
                last = lastFloor, onLast = { lastFloor = it.filter(Char::isDigit) },
                perFloor = perFloor, onPerFloor = { perFloor = it.filter(Char::isDigit) },
                onAdd = {
                    val f = floors.toIntOrNull() ?: 0; val s = firstFloor.toIntOrNull() ?: 0
                    val e = lastFloor.toIntOrNull() ?: 0; val p = perFloor.toIntOrNull() ?: 0
                    if (buildingName.isNotBlank() && f > 0 && s in 1..f && e in s..f && p > 0) scope.launch {
                        dao.addBuilding(Building(name = buildingName.trim(), totalFloors = f, firstCheckFloor = s, lastCheckFloor = e, peoplePerFloor = p))
                        buildingName = ""
                    } else message = "请检查楼栋名称和楼层参数。"
                }, onDelete = { b -> scope.launch {
                    if (dao.buildingHasHistory(b.name)) {
                        dao.updateBuilding(b.copy(enabled = false))
                        message = "${b.name} 已有历史排班，已停用而非删除，历史记录会保留。"
                    } else {
                        dao.deleteBuilding(b)
                        message = "楼栋已删除。"
                    }
                } },
                onUpdate = { updated -> scope.launch { dao.updateBuilding(updated); message = "楼栋设置已更新。" } }
            )
            3 -> OrganizationScreen(
                modifier = Modifier.padding(padding), members = members, buildings = buildings, logs = memberChangeLogs,
                onMemberUpdate = { member, group, buildingId -> scope.launch {
                    val before = "${member.groupName} / ${buildings.firstOrNull { it.id == member.buildingId }?.name ?: "未分配楼栋"}"
                    val after = "$group / ${buildings.firstOrNull { it.id == buildingId }?.name ?: "未分配楼栋"}"
                    dao.updateMember(member.copy(groupName = group, buildingId = buildingId))
                    dao.addMemberChangeLog(MemberChangeLog(memberId = member.id, memberName = member.name, changedAtEpochMillis = System.currentTimeMillis(), effectiveDate = LocalDate.now().toString(), changeType = "组织归属调整", beforeValue = before, afterValue = after, note = "仅影响生效日期之后的新排班；历史任务保持不变。"))
                    message = "${member.name} 的组织归属已更新。"
                } },
                onBuildingGroup = { building, group -> scope.launch {
                    dao.updateBuilding(building.copy(groupName = group))
                    message = "${building.name} 已归入$group。"
                } }
            )
            4 -> LeaveScreen(
                modifier = Modifier.padding(padding), members = members, leaves = leaves,
                memberId = leaveMemberId, onMember = { leaveMemberId = it },
                start = leaveStart, onStart = { leaveStart = it }, end = leaveEnd, onEnd = { leaveEnd = it },
                message = message,
                onSave = {
                    val id = leaveMemberId.toLongOrNull()
                    val datesValid = runCatching { LocalDate.parse(leaveStart); LocalDate.parse(leaveEnd) }.isSuccess
                    if (id != null && datesValid && leaveEnd >= leaveStart) scope.launch {
                        val overlap = dao.overlappingLeave(id, leaveStart, leaveEnd)
                        if (overlap != null) {
                            message = "该人员在此日期范围内已有请假记录，请先检查或撤销原记录，避免重复登记。"
                        } else {
                            val cancelled = dao.addLeaveAndCancelTasks(LeavePeriod(memberId = id, startDate = leaveStart, endDate = leaveEnd))
                            message = if (cancelled > 0) "请假已登记，已取消该成员 $cancelled 个已排任务。请到首页重新抽选空缺任务；其他日期不变。" else "请假已登记，后续排班将自动排除该成员。请假缺次不补排、不计欠账。"
                        }
                    } else message = "请检查人员和日期格式。"
                },
                onDelete = { item -> scope.launch { runCatching { dao.revokeLeaveAndAudit(item) }.onSuccess { message = "请假记录已撤销。此前取消的任务不会自动恢复，请检查受影响日期；操作已记入历史。" }.onFailure { message = "撤销请假失败：${it.message}" } } }
            )
            5 -> RecordsScreen(
                Modifier.padding(padding), assignments, rests, members, buildings, scheduleDays, operationLogs,
                onUpdateAssignment = { old, updated ->
                    scope.launch {
                        val duplicate = assignments.any { it.id != old.id && it.status == "已安排" && it.date == updated.date && it.memberId == updated.memberId }
                        val floorValid = buildings.firstOrNull { it.name == updated.buildingName }?.let { updated.floor in 1..it.totalFloors } ?: (updated.floor > 0)
                        if (duplicate) message = "同一天不能将同一人员安排到多个楼层。"
                        else if (!floorValid) message = "楼层超出该楼栋范围，请检查设置。"
                        else {
                            dao.updateAssignment(updated)
                            message = "排班任务已更新。"
                        }
                    }
                },
                onBackup = { backupLauncher.launch("查寝排班助手备份-${LocalDate.now()}.json") },
                onRestore = { confirmRestore = true },
                onExportCsv = { csvLauncher.launch("查寝排班表-${LocalDate.now()}.csv") },
                onUndoLatestDay = { date -> scope.launch { runCatching { dao.undoLatestScheduleDay(date) }.onSuccess { message = "已撤销 $date 的整日排班与轮休记录。" }.onFailure { message = "撤销失败：${it.message}" } } },
                message = message
            )
            6 -> StatisticsScreen(
                modifier = Modifier.padding(padding),
                members = members,
                assignments = assignments,
                rests = rests
            )

            7 -> BulkManagementScreen(
                modifier = Modifier.padding(padding),
                members = members,
                buildings = buildings,
                onBulkUpdate = { selected, group, buildingId, target ->
                    scope.launch {
                        selected.forEach { member ->
                            val oldBuilding = buildings.firstOrNull { it.id == member.buildingId }?.name ?: "未分配楼栋"
                            val newBuilding = buildings.firstOrNull { it.id == buildingId }?.name ?: "未分配楼栋"
                            val updated = member.copy(groupName = group, buildingId = buildingId, weeklyTarget = target ?: member.weeklyTarget)
                            dao.updateMember(updated)
                            dao.addMemberChangeLog(MemberChangeLog(
                                memberId = member.id, memberName = member.name,
                                changedAtEpochMillis = System.currentTimeMillis(),
                                effectiveDate = LocalDate.now().toString(),
                                changeType = "批量人员调整",
                                beforeValue = member.groupName + " / " + oldBuilding + " / 周目标" + member.weeklyTarget,
                                afterValue = group + " / " + newBuilding + " / 周目标" + updated.weeklyTarget,
                                note = "批量管理操作；历史排班快照保持不变，已生成的未来任务不会自动改写，请管理员检查受影响日期。"
                            ))
                        }
                        message = "已批量更新 " + selected.size + " 名成员。历史任务未改动，请检查已有未来排班。"
                    }
                },
                onBulkCreateBuildings = { newBuildings ->
                    scope.launch {
                        val existing = buildings.map { it.name.trim().lowercase() }.toSet()
                        val unique = newBuildings.filter { it.name.trim().lowercase() !in existing }
                        unique.forEach { dao.addBuilding(it) }
                        message = if (unique.isEmpty()) "没有新增楼栋：名称可能已存在。" else "已批量创建 " + unique.size + " 栋楼。"
                    }
                },
                message = message
            )
        }
        }
        }
    }
    }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("确认恢复备份？") },
            text = { Text("恢复操作会替换手机当前保存的全部人员、楼栋、请假、排班和轮休数据。建议先导出当前备份。") },
            confirmButton = { TextButton(onClick = {
                confirmRestore = false
                restoreLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
            }) { Text("继续选择备份") } },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("取消") } }
        )
    }
}

