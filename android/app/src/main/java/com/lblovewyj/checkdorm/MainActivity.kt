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

private val AppleBlue = Color(0xFF007AFF)
private val AppleBackground = Color(0xFFF2F2F7)
private val AppleSecondary = Color(0xFF8E8E93)

private data class MemberStatisticsRow(
    val name: String,
    val weeklyTarget: Int,
    val weekCount: Int,
    val totalAssignments: Int,
    val totalRests: Int,
    val active: Boolean
)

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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("查寝排班助手", fontWeight = FontWeight.SemiBold)
                        Text("本地排班 · 无需联网", style = MaterialTheme.typography.labelSmall, color = AppleSecondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = { TextButton(onClick = { tab = 7 }) { Text("批量管理") } }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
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
    ) { padding ->
        tabStateHolder.SaveableStateProvider(key = tab) {
        when (tab) {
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

@Composable
private fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun PageHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = AppleSecondary)
    }
}

@Composable
private fun SoftCard(content: @Composable ColumnScope.() -> Unit) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = AppleBlue)
            Text(label, style = MaterialTheme.typography.labelMedium, color = AppleSecondary)
        }
    }
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick = onClick, modifier = modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp), colors = ButtonDefaults.buttonColors(containerColor = AppleBlue)) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier, members: List<Member>, buildings: List<Building>, todayAssignments: List<Assignment>, todayRests: List<RestRecord>,
    message: String, selectedBuildingIds: Set<Long>, onToggleBuilding: (Long) -> Unit, inspectionMode: Boolean, onInspectionMode: (Boolean) -> Unit, onGenerate: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { PageHeading("今日查寝", "${LocalDate.now()} · 本周排班概览") }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("${members.count { it.active }}", "在用成员", Modifier.weight(1f))
                StatCard("${buildings.size}", "已配置楼栋", Modifier.weight(1f))
                StatCard("${todayRests.size}", "今日轮休", Modifier.weight(1f))
            }
        }
        item {
            SoftCard {
            Text("排班模式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !inspectionMode, onClick = { onInspectionMode(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("日常查寝") }
                SegmentedButton(selected = inspectionMode, onClick = { onInspectionMode(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("大检查") }
            }
            Text(if (inspectionMode) "大检查：允许跨楼栋、跨楼层调配人员。" else "日常：人员只能检查自己所属的楼栋，且人员组必须与楼栋匹配。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("选择检查楼栋", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("可多选", style = MaterialTheme.typography.labelSmall, color = AppleSecondary)
                }
                if (buildings.isEmpty()) Text("请先在「楼栋」页面添加楼栋。", color = AppleSecondary)
                else if (selectedBuildingIds.isEmpty()) Text("请至少选择一栋楼后再生成排班。", color = AppleSecondary)
                buildings.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = b.id in selectedBuildingIds, onCheckedChange = { onToggleBuilding(b.id) })
                        Column(Modifier.weight(1f)) {
                            Text(b.name, fontWeight = FontWeight.Medium)
                            Text("${b.firstCheckFloor}-${b.lastCheckFloor}层 · 每层${b.peoplePerFloor}人", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                PrimaryButton("生成 / 重新抽选今日排班", onGenerate)
                if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SoftCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("今日任务", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Text("${todayAssignments.size} 项", color = AppleSecondary, style = MaterialTheme.typography.labelMedium)
                }
                if (todayAssignments.isEmpty()) Text("暂时还没有排班结果。", color = AppleSecondary)
                else todayAssignments.sortedWith(compareBy<Assignment> { it.buildingName }.thenBy { it.floor }.thenBy { it.memberName }).forEachIndexed { index, a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                            Text("${index + 1}", Modifier.padding(horizontal = 11.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(a.memberName, fontWeight = FontWeight.SemiBold)
                            Text(a.buildingName, color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        Surface(color = Color(0x1A007AFF), shape = RoundedCornerShape(10.dp)) {
                            Text("${a.floor}层", Modifier.padding(horizontal = 13.dp, vertical = 8.dp), color = AppleBlue, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    if (index != todayAssignments.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
                if (todayRests.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Text("今日轮休 · ${todayRests.size} 人", fontWeight = FontWeight.SemiBold)
                    Text(todayRests.joinToString("、") { it.memberName }, color = AppleSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}



@Composable
private fun BulkManagementScreen(
    modifier: Modifier,
    members: List<Member>,
    buildings: List<Building>,
    onBulkUpdate: (List<Member>, String, Long?, Int?) -> Unit,
    onBulkCreateBuildings: (List<Building>) -> Unit,
    message: String
) {
    val groups = listOf("男生组", "女生组")
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedGroup by remember { mutableStateOf("男生组") }
    var selectedBuildingId by remember { mutableStateOf<Long?>(null) }
    var groupMenu by remember { mutableStateOf(false) }
    var buildingMenu by remember { mutableStateOf(false) }
    var targetText by remember { mutableStateOf("") }
    var showInactive by remember { mutableStateOf(false) }
    var buildingPrefix by remember { mutableStateOf("") }
    var buildingStart by remember { mutableStateOf("1") }
    var buildingEnd by remember { mutableStateOf("6") }
    var totalFloors by remember { mutableStateOf("6") }
    var firstFloor by remember { mutableStateOf("2") }
    var lastFloor by remember { mutableStateOf("6") }
    var peoplePerFloor by remember { mutableStateOf("2") }
    var buildingGroup by remember { mutableStateOf("男生组") }
    var buildingGroupMenu by remember { mutableStateOf(false) }
    var confirmCreate by remember { mutableStateOf(false) }
    var confirmUpdate by remember { mutableStateOf(false) }

    val visibleMembers = members.filter { showInactive || it.active }
    val selectedMembers = visibleMembers.filter { it.id in selectedIds }
    val floorCount = totalFloors.toIntOrNull() ?: 0
    val first = firstFloor.toIntOrNull() ?: 0
    val last = lastFloor.toIntOrNull() ?: 0
    val startNo = buildingStart.toIntOrNull() ?: 0
    val endNo = buildingEnd.toIntOrNull() ?: 0
    val perFloor = peoplePerFloor.toIntOrNull() ?: 0
    val previewNames = if (buildingPrefix.isNotBlank() && startNo > 0 && endNo >= startNo && endNo - startNo <= 29) {
        (startNo..endNo).map { buildingPrefix.trim() + it + "号楼" }
    } else emptyList()
    val validBuildingConfig = previewNames.isNotEmpty() && floorCount > 0 && first in 1..floorCount && last in first..floorCount && perFloor > 0

    ScreenColumn(modifier) {
        PageHeading("批量管理", "一次调整多人归属，或按编号批量创建楼栋")
        SoftCard {
            Text("批量修改人员", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("选择成员后统一修改人员组、所属楼栋和每周目标。每周目标留空时保留原值。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("成员选择 · 已选 " + selectedIds.size + " 人", modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                TextButton(onClick = { selectedIds = visibleMembers.map { it.id }.toSet() }) { Text("全选") }
                TextButton(onClick = { selectedIds = emptySet() }) { Text("清空") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !showInactive, onClick = { showInactive = false; selectedIds = selectedIds.intersect(members.filter { it.active }.map { it.id }.toSet()) }, label = { Text("仅在用") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = showInactive, onClick = { showInactive = true }, label = { Text("包含停用") })
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                visibleMembers.forEach { member ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = member.id in selectedIds, onCheckedChange = { checked ->
                            selectedIds = if (checked) selectedIds + member.id else selectedIds - member.id
                        })
                        Column(Modifier.weight(1f)) {
                            Text(member.name, fontWeight = FontWeight.Medium)
                            Text(member.groupName + " · " + (buildings.firstOrNull { it.id == member.buildingId }?.name ?: "未分配楼栋") + " · 周目标" + member.weeklyTarget, color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        if (!member.active) Text("停用", color = AppleSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
            Text("统一设置", fontWeight = FontWeight.SemiBold)
            Box {
                OutlinedButton(onClick = { groupMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("人员组：" + selectedGroup) }
                DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                    groups.forEach { group -> DropdownMenuItem(text = { Text(group) }, onClick = { selectedGroup = group; selectedBuildingId = null; groupMenu = false }) }
                }
            }
            Box {
                val buildingLabel = buildings.firstOrNull { it.id == selectedBuildingId }?.name ?: "不指定楼栋"
                OutlinedButton(onClick = { buildingMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("所属楼栋：" + buildingLabel) }
                DropdownMenu(expanded = buildingMenu, onDismissRequest = { buildingMenu = false }) {
                    DropdownMenuItem(text = { Text("不指定楼栋") }, onClick = { selectedBuildingId = null; buildingMenu = false })
                    buildings.filter { it.enabled && it.groupName == selectedGroup }.forEach { building ->
                        DropdownMenuItem(text = { Text(building.name) }, onClick = { selectedBuildingId = building.id; buildingMenu = false })
                    }
                }
            }
            OutlinedTextField(value = targetText, onValueChange = { targetText = it.filter(Char::isDigit).take(2) }, modifier = Modifier.fillMaxWidth(), label = { Text("每周查寝目标（留空则保持原值）") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Button(onClick = { confirmUpdate = true }, enabled = selectedMembers.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text("批量应用到 " + selectedMembers.size + " 人")
            }
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        SoftCard {
            Text("批量创建楼栋", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("例如前缀填“男生宿舍”，编号 1 到 6，将创建男生宿舍1号楼至男生宿舍6号楼。每栋楼使用相同楼层配置。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(buildingPrefix, { buildingPrefix = it }, modifier = Modifier.fillMaxWidth(), label = { Text("楼栋名称前缀") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(buildingStart, { buildingStart = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("起始编号") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(buildingEnd, { buildingEnd = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("结束编号") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(totalFloors, { totalFloors = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("总楼层") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(peoplePerFloor, { peoplePerFloor = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("每层任务人数") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(firstFloor, { firstFloor = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("检查起始层") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(lastFloor, { lastFloor = it.filter(Char::isDigit) }, modifier = Modifier.weight(1f), label = { Text("检查结束层") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Box {
                OutlinedButton(onClick = { buildingGroupMenu = true }, modifier = Modifier.fillMaxWidth()) { Text("归属人员组：" + buildingGroup) }
                DropdownMenu(expanded = buildingGroupMenu, onDismissRequest = { buildingGroupMenu = false }) {
                    groups.forEach { group -> DropdownMenuItem(text = { Text(group) }, onClick = { buildingGroup = group; buildingGroupMenu = false }) }
                }
            }
            Text(if (validBuildingConfig) "将创建 " + previewNames.size + " 栋：" + previewNames.joinToString("、") else "请填写前缀、有效编号范围和楼层参数；单次最多创建30栋。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { confirmCreate = true }, enabled = validBuildingConfig, modifier = Modifier.fillMaxWidth()) { Text("预览并批量创建") }
        }
    }
    if (confirmUpdate) {
        val destination = buildings.firstOrNull { it.id == selectedBuildingId }?.name ?: "未分配楼栋"
        AlertDialog(
            onDismissRequest = { confirmUpdate = false },
            title = { Text("确认批量修改人员？") },
            text = { Text("将修改 " + selectedMembers.size + " 名成员，统一归入" + selectedGroup + "、" + destination + "；" + (targetText.toIntOrNull()?.let { "每周目标设为" + it + "次。" } ?: "每个人的每周目标保持不变。") + "历史排班不会被改写。") },
            confirmButton = {
                TextButton(onClick = {
                    onBulkUpdate(selectedMembers, selectedGroup, selectedBuildingId, targetText.toIntOrNull())
                    confirmUpdate = false
                }) { Text("确认修改") }
            },
            dismissButton = { TextButton(onClick = { confirmUpdate = false }) { Text("取消") } }
        )
    }
    if (confirmCreate) {
        val namesAlreadyUsed = previewNames.filter { candidate -> buildings.any { it.name.trim().equals(candidate, ignoreCase = true) } }
        AlertDialog(
            onDismissRequest = { confirmCreate = false },
            title = { Text("确认批量创建楼栋？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("将创建 " + (previewNames.size - namesAlreadyUsed.size) + " 栋新楼，归属" + buildingGroup + "。")
                    Text("楼层：共" + floorCount + "层，查寝" + first + "至" + last + "层，每层" + perFloor + "个任务位。")
                    if (namesAlreadyUsed.isNotEmpty()) Text("以下重名楼栋将自动跳过：" + namesAlreadyUsed.joinToString("、"))
                    Text(previewNames.joinToString("、"), color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val newBuildings = previewNames.filterNot { it in namesAlreadyUsed }.map { name ->
                        Building(name = name, totalFloors = floorCount, firstCheckFloor = first, lastCheckFloor = last, peoplePerFloor = perFloor, groupName = buildingGroup)
                    }
                    onBulkCreateBuildings(newBuildings)
                    confirmCreate = false
                }) { Text("确认创建") }
            },
            dismissButton = { TextButton(onClick = { confirmCreate = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun OrganizationScreen(
    modifier: Modifier, members: List<Member>, buildings: List<Building>, logs: List<MemberChangeLog>,
    onMemberUpdate: (Member, String, Long?) -> Unit, onBuildingGroup: (Building, String) -> Unit
) {
    var expandedMember by remember { mutableStateOf<Long?>(null) }
    var expandedBuilding by remember { mutableStateOf<Long?>(null) }
    val groups = listOf("男生组", "女生组")
    ScreenColumn(modifier) {
        PageHeading("组织架构", "人员组、楼栋归属与变更历史")
        SoftCard {
            Text("组织概览", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(members.count { it.active && it.groupName == "男生组" }.toString(), "男生在用", Modifier.weight(1f))
                StatCard(members.count { it.active && it.groupName == "女生组" }.toString(), "女生在用", Modifier.weight(1f))
                StatCard(members.count { it.active && it.buildingId == null }.toString(), "未分配楼栋", Modifier.weight(1f))
            }
            Text("新成员先在人员页添加，再在这里指定人员组和所属楼栋。未分配楼栋的成员不会进入日常排班。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Text("楼栋归属", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        buildings.forEach { building ->
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(building.name, fontWeight = FontWeight.Medium)
                        Text(building.groupName + " · " + building.firstCheckFloor + "-" + building.lastCheckFloor + "层", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        TextButton(onClick = { expandedBuilding = if (expandedBuilding == building.id) null else building.id }) { Text("调整组别") }
                        DropdownMenu(expanded = expandedBuilding == building.id, onDismissRequest = { expandedBuilding = null }) {
                            groups.forEach { group -> DropdownMenuItem(text = { Text(group) }, onClick = { expandedBuilding = null; onBuildingGroup(building, group) }) }
                        }
                    }
                }
            }
        }
        Text("人员归属", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        members.forEach { member ->
            val buildingName = buildings.firstOrNull { it.id == member.buildingId }?.name ?: "未分配楼栋"
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(member.name, fontWeight = FontWeight.SemiBold)
                        Text(member.groupName + " · " + buildingName + " · " + if (member.active) "在用" else "已停用", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        TextButton(onClick = { expandedMember = if (expandedMember == member.id) null else member.id }) { Text("调整归属") }
                        DropdownMenu(expanded = expandedMember == member.id, onDismissRequest = { expandedMember = null }) {
                            groups.forEach { group -> DropdownMenuItem(text = { Text("设为" + group) }, onClick = { expandedMember = null; onMemberUpdate(member, group, member.buildingId) }) }
                            Divider()
                            buildings.filter { it.enabled }.forEach { building ->
                                DropdownMenuItem(text = { Text("归属" + building.name + " · " + building.groupName) }, onClick = { expandedMember = null; onMemberUpdate(member, building.groupName, building.id) })
                            }
                            DropdownMenuItem(text = { Text("清除楼栋归属") }, onClick = { expandedMember = null; onMemberUpdate(member, member.groupName, null) })
                        }
                    }
                }
            }
        }
        Text("人员变更历史 · " + logs.size + "条", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (logs.isEmpty()) Text("新版本开始记录人员加入、调组和楼栋调动。", color = AppleSecondary)
        logs.take(100).forEach { log ->
            Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(log.memberName + " · " + log.changeType, fontWeight = FontWeight.Medium)
                    Text("生效日期：" + log.effectiveDate, color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                    if (log.beforeValue.isNotBlank() || log.afterValue.isNotBlank()) Text(log.beforeValue + " → " + log.afterValue, style = MaterialTheme.typography.bodySmall)
                    if (log.note.isNotBlank()) Text(log.note, color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun MembersScreen(modifier: Modifier, members: List<Member>, assignments: List<Assignment>, rests: List<RestRecord>, leaves: List<LeavePeriod>, name: String, onName: (String) -> Unit, target: String, onTarget: (String) -> Unit, onAdd: () -> Unit, onBulkAdd: (List<Pair<String, Int>>) -> Unit, onDelete: (Member) -> Unit, onHardDelete: (Member) -> Unit, onReactivate: (Member) -> Unit, onUpdateMember: (Member, String, Int) -> Unit) {
    var searchText by remember { mutableStateOf("") }
    var showInactive by remember { mutableStateOf(false) }
    var detailMember by remember { mutableStateOf<Member?>(null) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var editingName by remember { mutableStateOf("") }
    var editingTarget by remember { mutableStateOf("3") }
    var confirmingMember by remember { mutableStateOf<Member?>(null) }
    var deletingMember by remember { mutableStateOf<Member?>(null) }
    var showBulkAdd by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }
    val visibleMembers = members.filter { (showInactive || it.active) && (searchText.isBlank() || it.name.contains(searchText.trim(), ignoreCase = true)) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 40.dp)
    ) {
        item { PageHeading("人员管理", "维护成员名单与个人每周任务次数") }
        item {
            SoftCard {
                OutlinedTextField(name, onName, modifier = Modifier.fillMaxWidth(), label = { Text("成员姓名") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                OutlinedTextField(target, onTarget, modifier = Modifier.fillMaxWidth(), label = { Text("每周查寝次数") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
                PrimaryButton("添加成员", onAdd)
                OutlinedButton(onClick = { bulkText = ""; showBulkAdd = true }, modifier = Modifier.fillMaxWidth()) { Text("批量添加人员") }
            }
        }
        item { Text("成员列表 · ${members.count { it.active }}名在用 / ${members.size}人", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        item {
            OutlinedTextField(value = searchText, onValueChange = { searchText = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Default.Search, contentDescription = "搜索") }, placeholder = { Text("搜索姓名") }, shape = RoundedCornerShape(14.dp))
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !showInactive, onClick = { showInactive = false }, label = { Text("仅在用") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = showInactive, onClick = { showInactive = true }, label = { Text("全部成员") })
            }
        }
        if (visibleMembers.isEmpty()) item { Text(if (members.isEmpty()) "还没有成员，请先添加人员。" else "没有找到符合条件的成员。", color = AppleSecondary, modifier = Modifier.padding(vertical = 20.dp)) }
        items(visibleMembers, key = { it.id }) { m ->
            val hasHistory = assignments.any { it.memberId == m.id } || rests.any { it.memberId == m.id } || leaves.any { it.memberId == m.id }
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(0.dp)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Icon(Icons.Default.Person, contentDescription = "成员", modifier = Modifier.padding(9.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(m.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text("每周目标 ${m.weeklyTarget} 次 · 连续工作 ${m.consecutiveWorkDays} 天 · ${if (m.active) "启用" else "已停用"}", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { detailMember = m }) { Text("详情") }
                        TextButton(onClick = { editingMember = m; editingName = m.name; editingTarget = m.weeklyTarget.toString() }) { Text("编辑") }
                        TextButton(onClick = { if (m.active) confirmingMember = m else onReactivate(m) }) { Text(if (m.active) "停用" else "启用") }
                        if (!hasHistory) TextButton(onClick = { deletingMember = m }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }


    if (showBulkAdd) {
        val existingNames = members.map { it.name.trim().lowercase() }.toSet()
        val parsed = bulkText.lines().mapNotNull { line ->
            val parts = line.trim().split(Regex("[,，\\t]"), limit = 2)
            val personName = parts.firstOrNull()?.trim().orEmpty()
            if (personName.isBlank()) null else {
                val count = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 3
                personName to count
            }
        }.distinctBy { it.first.lowercase() }.filterNot { it.first.lowercase() in existingNames }
        AlertDialog(
            onDismissRequest = { showBulkAdd = false },
            title = { Text("批量添加人员") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("每行一人。可只填姓名，也可用逗号或 Tab 分隔每周查寝次数；未填写时默认 3 次。重复姓名会自动跳过。")
                    OutlinedTextField(
                        value = bulkText,
                        onValueChange = { bulkText = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 280.dp),
                        placeholder = { Text("张三\\n李四\\n王五,3") },
                        minLines = 5,
                        maxLines = 10
                    )
                    Text("识别到 ${parsed.size} 名新成员", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = parsed.isNotEmpty(), onClick = {
                    onBulkAdd(parsed)
                    showBulkAdd = false
                    bulkText = ""
                }) { Text("导入 ${parsed.size} 人") }
            },
            dismissButton = { TextButton(onClick = { showBulkAdd = false }) { Text("取消") } }
        )
    }

    detailMember?.let { member ->
        val personAssignments = assignments.filter { it.memberId == member.id && it.status == "已安排" }.sortedByDescending { it.date }
        val personRests = rests.filter { it.memberId == member.id }.sortedByDescending { it.date }
        val personLeaves = leaves.filter { it.memberId == member.id }.sortedByDescending { it.startDate }
        AlertDialog(onDismissRequest = { detailMember = null }, title = { Text("${member.name} · 个人档案") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("每周目标 ${member.weeklyTarget} 次 · 当前连续工作 ${member.consecutiveWorkDays} 天")
                Text("累计查寝 ${personAssignments.size} 次 · 累计轮休 ${personRests.size} 次", color = AppleSecondary)
                HorizontalDivider()
                Text("最近查寝记录", fontWeight = FontWeight.SemiBold)
                if (personAssignments.isEmpty()) Text("暂无查寝记录", color = AppleSecondary) else personAssignments.take(5).forEach { Text("${it.date}  ${it.buildingName} · ${it.floor}层") }
                HorizontalDivider()
                Text("最近轮休", fontWeight = FontWeight.SemiBold)
                if (personRests.isEmpty()) Text("暂无轮休记录", color = AppleSecondary) else personRests.take(3).forEach { Text("${it.date} · ${it.sourceGroup}") }
                HorizontalDivider()
                Text("请假记录 · ${personLeaves.size} 条", fontWeight = FontWeight.SemiBold)
                if (personLeaves.isEmpty()) Text("暂无请假记录", color = AppleSecondary) else personLeaves.take(3).forEach { Text("${it.startDate} 至 ${it.endDate}") }
            } }, confirmButton = { TextButton(onClick = { detailMember = null }) { Text("关闭") } })
    }
    confirmingMember?.let { member ->
        AlertDialog(onDismissRequest = { confirmingMember = null }, title = { Text("确认停用成员？") },
            text = { Text("停用 ${member.name} 后，该成员将不再参与后续排班。已有查寝、轮休和请假历史都会保留，不会被删除；之后仍可重新启用。") },
            confirmButton = { TextButton(onClick = { confirmingMember = null; onDelete(member) }) { Text("确认停用") } },
            dismissButton = { TextButton(onClick = { confirmingMember = null }) { Text("取消") } })
    }
    deletingMember?.let { member ->
        AlertDialog(
            onDismissRequest = { deletingMember = null },
            title = { Text("永久删除成员？") },
            text = { Text("确定删除“${member.name}”吗？该成员目前没有查寝、轮休或请假记录。删除后会从成员名单中移除，无法直接恢复。") },
            confirmButton = { TextButton(onClick = { deletingMember = null; onHardDelete(member) }) { Text("确认删除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deletingMember = null }) { Text("取消") } }
        )
    }
    editingMember?.let { member ->
        AlertDialog(onDismissRequest = { editingMember = null }, title = { Text("编辑成员") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = editingName, onValueChange = { editingName = it }, label = { Text("成员姓名") }, singleLine = true)
                OutlinedTextField(value = editingTarget, onValueChange = { editingTarget = it.filter(Char::isDigit) }, label = { Text("每周查寝次数") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            } },
            confirmButton = { TextButton(onClick = { val value = editingTarget.toIntOrNull(); if (editingName.isNotBlank() && value != null) { onUpdateMember(member, editingName.trim(), value); editingMember = null } }) { Text("保存") } },
            dismissButton = { TextButton(onClick = { editingMember = null }) { Text("取消") } })
    }
}


@Composable
private fun BuildingsScreen(
    modifier: Modifier, buildings: List<Building>, name: String, onName: (String) -> Unit,
    floors: String, onFloors: (String) -> Unit, first: String, onFirst: (String) -> Unit,
    last: String, onLast: (String) -> Unit, perFloor: String, onPerFloor: (String) -> Unit,
    onAdd: () -> Unit, onDelete: (Building) -> Unit, onUpdate: (Building) -> Unit
) {
    var editingBuilding by remember { mutableStateOf<Building?>(null) }
    var confirmingDelete by remember { mutableStateOf<Building?>(null) }
    ScreenColumn(modifier) {
        PageHeading("楼栋管理", "楼层数量与每层人数均可独立设置")
        SoftCard {
            OutlinedTextField(name, onName, modifier = Modifier.fillMaxWidth(), label = { Text("楼栋名称，如 1号楼") }, singleLine = true, shape = RoundedCornerShape(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(floors, onFloors, "总楼层", Modifier.weight(1f))
                NumberField(perFloor, onPerFloor, "每层人数", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberField(first, onFirst, "检查起始层", Modifier.weight(1f))
                NumberField(last, onLast, "检查结束层", Modifier.weight(1f))
            }
            PrimaryButton("添加楼栋", onAdd)
        }
        Text("已添加楼栋 · ${buildings.size}栋", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            buildings.forEach { b ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(0.dp)) {
                    ListItem(
                        headlineContent = { Text(b.name, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("总${b.totalFloors}层 · 检查${b.firstCheckFloor}-${b.lastCheckFloor}层 · 每层${b.peoplePerFloor}人") },
                        trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { editingBuilding = b }) { Text("编辑") }
                            IconButton(onClick = { confirmingDelete = b }) { Icon(Icons.Default.DeleteOutline, "删除楼栋", tint = AppleSecondary) }
                        } },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            
            }
        }
    }
    editingBuilding?.let { building ->
        BuildingEditDialog(building = building, onDismiss = { editingBuilding = null }, onSave = { updated -> onUpdate(updated); editingBuilding = null })
    }
    confirmingDelete?.let { building ->
        AlertDialog(
            onDismissRequest = { confirmingDelete = null },
            title = { Text("确认删除楼栋？") },
            text = { Text("将检查 ${building.name} 是否存在历史排班。若已有历史记录，系统会停用该楼栋并保留历史；没有历史记录时才会彻底删除。") },
            confirmButton = { TextButton(onClick = { confirmingDelete = null; onDelete(building) }) { Text("继续") } },
            dismissButton = { TextButton(onClick = { confirmingDelete = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun BuildingEditDialog(building: Building, onDismiss: () -> Unit, onSave: (Building) -> Unit) {
    var name by remember(building.id) { mutableStateOf(building.name) }
    var total by remember(building.id) { mutableStateOf(building.totalFloors.toString()) }
    var first by remember(building.id) { mutableStateOf(building.firstCheckFloor.toString()) }
    var last by remember(building.id) { mutableStateOf(building.lastCheckFloor.toString()) }
    var perFloor by remember(building.id) { mutableStateOf(building.peoplePerFloor.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑楼栋") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("楼栋名称") }, singleLine = true)
            NumberField(total, { total = it }, "总楼层")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField(first, { first = it }, "起始层", Modifier.weight(1f))
                NumberField(last, { last = it }, "结束层", Modifier.weight(1f))
            }
            NumberField(perFloor, { perFloor = it }, "每层人数")
        } },
        confirmButton = { TextButton(onClick = {
            val t = total.toIntOrNull(); val f = first.toIntOrNull(); val l = last.toIntOrNull(); val p = perFloor.toIntOrNull()
            if (name.isNotBlank() && t != null && f != null && l != null && p != null && t > 0 && f in 1..t && l in f..t && p > 0) {
                onSave(building.copy(name = name.trim(), totalFloors = t, firstCheckFloor = f, lastCheckFloor = l, peoplePerFloor = p))
            }
        }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun NumberField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, onValue, modifier = modifier, label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeaveScreen(modifier: Modifier, members: List<Member>, leaves: List<LeavePeriod>, memberId: String, onMember: (String) -> Unit, start: String, onStart: (String) -> Unit, end: String, onEnd: (String) -> Unit, message: String, onSave: () -> Unit, onDelete: (LeavePeriod) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<LeavePeriod?>(null) }
    ScreenColumn(modifier) {
        PageHeading("请假管理", "请假期间不参与排班，缺次不补排、不计欠账")
        SoftCard {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
                OutlinedTextField(members.firstOrNull { it.id.toString() == memberId }?.name.orEmpty(), {}, readOnly = true, label = { Text("选择请假人员") }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    members.filter { it.active }.forEach { m -> DropdownMenuItem(text = { Text(m.name) }, onClick = { onMember(m.id.toString()); expanded = false }) }
                }
            }
            DatePickerField(label = "开始日期", value = start, onValueChange = onStart)
            DatePickerField(label = "结束日期", value = end, onValueChange = onEnd)
            PrimaryButton("保存请假记录", onSave)
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        Text("请假记录 · ${leaves.size}条", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            leaves.forEach { l ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(0.dp)) {
                    ListItem(headlineContent = { Text(members.firstOrNull { it.id == l.memberId }?.name ?: "已删除成员") }, supportingContent = { Text("${l.startDate} 至 ${l.endDate}") }, trailingContent = { IconButton(onClick = { pendingDelete = l }) { Icon(Icons.Default.DeleteOutline, "撤销请假记录", tint = AppleSecondary) } }, colors = ListItemDefaults.colors(containerColor = Color.Transparent))
                }
            
            }
        }
    }
    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("撤销这条请假记录？") },
            text = { Text("撤销后，该成员将恢复参与后续排班。但此前因请假取消的任务不会自动恢复，请人工检查受影响日期。此操作会写入操作历史。") },
            confirmButton = { TextButton(onClick = { pendingDelete = null; onDelete(item) }) { Text("确认撤销") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("保留记录") } }
        )
    }
}

@Composable
private fun RecordsScreen(
    modifier: Modifier,
    assignments: List<Assignment>,
    rests: List<RestRecord>,
    members: List<Member>,
    buildings: List<Building>,
    scheduleDays: List<ScheduleDay>,
    operationLogs: List<ScheduleOperationLog>,
    onUpdateAssignment: (Assignment, Assignment) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onUndoLatestDay: (String) -> Unit,
    message: String
) {
    var confirmUndo by remember { mutableStateOf(false) }
    val latestGeneratedDay = scheduleDays.firstOrNull()?.date
    ScreenColumn(modifier) {
        PageHeading("排班记录", "查看历史任务与轮休情况")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("${assignments.size}", "累计任务", Modifier.weight(1f))
            StatCard("${rests.size}", "累计轮休", Modifier.weight(1f))
        }
        SoftCard {
            Text("排班撤销", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(latestGeneratedDay?.let { "最近生成日期：$it。可撤销最新日期；重新抽选会保留操作历史。" } ?: "目前没有可撤销的生成记录。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { confirmUndo = true }, enabled = latestGeneratedDay != null, modifier = Modifier.fillMaxWidth()) { Text("撤销最近一次整日排班") }
        }
        SoftCard {
            Text("每日排班生成记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (scheduleDays.isEmpty()) Text("暂无生成记录。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            scheduleDays.take(10).forEach { day ->
                val generatedAt = runCatching { java.time.Instant.ofEpochMilli(day.generatedAtEpochMillis).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) }.getOrDefault("时间未知")
                Text(day.date, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                Text("生成时间：$generatedAt", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        SoftCard {
            Text("操作历史", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (operationLogs.isEmpty()) Text("暂无操作记录。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            operationLogs.take(30).forEach { log ->
                val operatedAt = runCatching { java.time.Instant.ofEpochMilli(log.operatedAtEpochMillis).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm:ss")) }.getOrDefault("时间未知")
                Text("${log.date} · $operatedAt · ${log.operation}", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                Text(log.detail, color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        SoftCard {
            Text("数据备份与恢复", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("备份包含人员、楼栋、请假、排班历史、轮休和每日生成状态。恢复会替换当前本地数据，建议先备份现有数据。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            val backupContext = LocalContext.current
            val lastBackupMillis = remember(message) { backupContext.getSharedPreferences("checkdorm_prefs", android.content.Context.MODE_PRIVATE).getLong("last_backup_millis", 0L) }
            val backupReminder = if (lastBackupMillis == 0L) {
                "尚未备份过。卸载应用会清空全部记录，建议现在导出一份。"
            } else {
                val days = (System.currentTimeMillis() - lastBackupMillis) / 86_400_000L
                if (days >= 7) "距上次备份已 $days 天，建议重新导出一份。" else "距上次备份 $days 天。"
            }
            Text(backupReminder, color = if (lastBackupMillis == 0L || (System.currentTimeMillis() - lastBackupMillis) / 86_400_000L >= 7) MaterialTheme.colorScheme.error else AppleSecondary, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBackup, modifier = Modifier.weight(1f)) { Text("导出备份") }
                Button(onClick = onRestore, modifier = Modifier.weight(1f)) { Text("恢复备份") }
            }
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        Text("最近查寝任务（点击编辑可调整人员、楼栋和楼层）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            assignments.forEach { assignment ->
                var editing by remember(assignment.id) { mutableStateOf(false) }
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(0.dp)) {
                    ListItem(
                        headlineContent = { Text(assignment.memberName, fontWeight = FontWeight.Medium) },
                        supportingContent = { Text("${assignment.date} · ${assignment.buildingName} · ${assignment.floor}层${if (assignment.status == "因请假取消") " · 因请假取消" else ""}") },
                        trailingContent = { if (assignment.status == "已安排") TextButton(onClick = { editing = true }) { Text("编辑") } else Text("已取消", color = AppleSecondary, style = MaterialTheme.typography.labelMedium) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                if (editing) AssignmentEditDialog(
                    assignment = assignment,
                    members = members,
                    buildings = buildings,
                    onDismiss = { editing = false },
                    onSave = { updated -> onUpdateAssignment(assignment, updated); editing = false }
                )
            
            }
        }
    }
    if (confirmUndo) {
        AlertDialog(
            onDismissRequest = { confirmUndo = false },
            title = { Text("撤销整日排班？") },
            text = { Text("将删除 ${latestGeneratedDay ?: "该日期"} 的排班任务、轮休记录和生成标记。只有最近一次生成日期可以撤销。建议先导出备份。") },
            confirmButton = { TextButton(onClick = { confirmUndo = false; latestGeneratedDay?.let(onUndoLatestDay) }) { Text("确认撤销") } },
            dismissButton = { TextButton(onClick = { confirmUndo = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun StatisticsScreen(
    modifier: Modifier,
    members: List<Member>,
    assignments: List<Assignment>,
    rests: List<RestRecord>
) {
    val today = LocalDate.now()
    val weekStart = today.with(DayOfWeek.MONDAY)
    val weekEnd = today.with(DayOfWeek.SUNDAY)
    val weekStartText = weekStart.toString()
    val weekEndText = weekEnd.toString()
    val weekAssignments = assignments.filter { it.date in weekStartText..weekEndText && it.status == "已安排" }
    val weekRests = rests.filter { it.date in weekStartText..weekEndText }
    val activeCount = members.count { it.active }
    val weeklyRows = (members.map { it.id } + assignments.map { it.memberId } + rests.map { it.memberId }).distinct().map { id ->
        val member = members.firstOrNull { it.id == id }
        val memberAssignments = assignments.filter { it.memberId == id && it.status == "已安排" }
        val memberRests = rests.filter { it.memberId == id }
        MemberStatisticsRow(
            name = member?.name ?: memberAssignments.firstOrNull()?.memberName ?: memberRests.firstOrNull()?.memberName ?: "未知成员",
            weeklyTarget = member?.weeklyTarget ?: 0,
            weekCount = memberAssignments.count { it.date in weekStartText..weekEndText },
            totalAssignments = memberAssignments.size,
            totalRests = memberRests.size,
            active = member?.active ?: false
        )
    }.sortedWith(compareByDescending<MemberStatisticsRow> { it.weekCount }.thenBy { it.name })

    ScreenColumn(modifier) {
        PageHeading("数据统计", "按自然周汇总查寝任务与轮休情况")
        Text("统计周期：$weekStart 至 $weekEnd", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("${weekAssignments.size}", "本周查寝任务", Modifier.weight(1f))
            StatCard("${weekRests.size}", "本周轮休人数次", Modifier.weight(1f))
            StatCard("$activeCount", "启用成员", Modifier.weight(1f))
        }
        SoftCard {
            Text("本周每日任务", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val dailyCounts = (0L..6L).map { offset ->
                val day = weekStart.plusDays(offset)
                day to weekAssignments.count { it.date == day.toString() }
            }
            val maxCount = (dailyCounts.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
            dailyCounts.forEach { (day, count) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${day.monthValue}/${day.dayOfMonth}", modifier = Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium, color = AppleSecondary)
                    Box(Modifier.weight(1f).height(10.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))) {
                        Box(Modifier.fillMaxWidth(count.toFloat() / maxCount).fillMaxHeight().background(AppleBlue, RoundedCornerShape(8.dp)))
                    }
                    Text("$count", modifier = Modifier.width(28.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        SoftCard {
            Text("成员任务统计", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("本周次数 / 每周目标 · 累计任务 · 累计轮休；包含暂无排班记录的成员", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            if (weeklyRows.isEmpty()) {
                Text("暂无统计数据。生成排班后，这里会显示成员任务情况。", color = AppleSecondary)
            } else {
                weeklyRows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(row.name, fontWeight = FontWeight.Medium)
                            Text("累计 ${row.totalAssignments} 次 · 轮休 ${row.totalRests} 次${if (row.active) "" else " · 已停用"}", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
                        }
                        Text("${row.weekCount} / ${row.weeklyTarget}", color = AppleBlue, fontWeight = FontWeight.SemiBold)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
        SoftCard {
            Text("统计口径", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("查寝任务按楼层分配条数统计；轮休按每条轮休记录统计。同一成员在不同楼层的任务会分别计数。每周从周一开始。", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AssignmentEditDialog(
    assignment: Assignment,
    members: List<Member>,
    buildings: List<Building>,
    onDismiss: () -> Unit,
    onSave: (Assignment) -> Unit
) {
    var memberId by remember(assignment.id) { mutableLongStateOf(assignment.memberId) }
    var buildingName by remember(assignment.id) { mutableStateOf(assignment.buildingName) }
    var floorText by remember(assignment.id) { mutableStateOf(assignment.floor.toString()) }
    var memberMenu by remember { mutableStateOf(false) }
    var buildingMenu by remember { mutableStateOf(false) }
    val selectedMember = members.firstOrNull { it.id == memberId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("调整排班任务") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ExposedDropdownMenuBox(expanded = memberMenu, onExpandedChange = { memberMenu = it }) {
                    OutlinedTextField(
                        value = selectedMember?.name ?: assignment.memberName,
                        onValueChange = {}, readOnly = true, label = { Text("查寝人员") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = memberMenu) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = memberMenu, onDismissRequest = { memberMenu = false }) {
                        members.filter { it.active }.forEach { member -> DropdownMenuItem(text = { Text(member.name) }, onClick = { memberId = member.id; memberMenu = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = buildingMenu, onExpandedChange = { buildingMenu = it }) {
                    OutlinedTextField(
                        value = buildingName, onValueChange = {}, readOnly = true, label = { Text("楼栋") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = buildingMenu) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = buildingMenu, onDismissRequest = { buildingMenu = false }) {
                        buildings.forEach { building -> DropdownMenuItem(text = { Text(building.name) }, onClick = { buildingName = building.name; buildingMenu = false }) }
                    }
                }
                OutlinedTextField(value = floorText, onValueChange = { floorText = it.filter(Char::isDigit) }, label = { Text("楼层") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Text("修改后会保留原任务日期；同一天同一人员不能重复安排。", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val floor = floorText.toIntOrNull()
                if (selectedMember != null && floor != null && floor > 0 && buildingName.isNotBlank()) {
                    onSave(assignment.copy(memberId = selectedMember.id, memberName = selectedMember.name, buildingName = buildingName, floor = floor))
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(label: String, value: String, onValueChange: (String) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val initialMillis = remember(value) {
        runCatching { LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            trailingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = "选择日期") },
            modifier = Modifier.fillMaxWidth()
        )
        // Transparent overlay so tapping anywhere on the field opens the picker.
        Box(modifier = Modifier.matchParentSize().clickable { showPicker = true })
    }
    if (showPicker) {
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        onValueChange(java.time.Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString())
                    }
                    showPicker = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("取消") } }
        ) { DatePicker(state = pickerState) }
    }
}
