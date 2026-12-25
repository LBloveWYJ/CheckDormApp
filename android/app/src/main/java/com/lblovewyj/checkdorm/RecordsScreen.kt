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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.CalendarMonth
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




@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecordsScreen(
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
    onExportCsv: () -> Unit,
    onUndoLatestDay: (String) -> Unit,
    onCloudUpload: () -> Unit = {},
    onCloudDownload: () -> Unit = {},
    message: String
) {
    var confirmUndo by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf("全部") }
    val latestGeneratedDay = scheduleDays.firstOrNull()?.date
    ScreenColumn(modifier) {
        PageHeading("排班记录", "查看历史任务与轮休情况")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("${assignments.size}", "累计任务", Modifier.weight(1f))
            StatCard("${rests.size}", "累计轮休", Modifier.weight(1f))
        }
        SoftCard {
            SectionTitle(Icons.Default.History, "排班撤销")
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
            SectionTitle(Icons.Default.Backup, "数据备份与恢复")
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
            OutlinedButton(onClick = onExportCsv, modifier = Modifier.fillMaxWidth()) { Text("导出排班表（CSV）") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onCloudUpload, modifier = Modifier.weight(1f)) { Text("上传到云端") }
                OutlinedButton(onClick = onCloudDownload, modifier = Modifier.weight(1f)) { Text("从云端恢复") }
            }
            val syncPrefs = LocalContext.current.getSharedPreferences("checkdorm_prefs", android.content.Context.MODE_PRIVATE)
            var syncCodeText by remember { mutableStateOf(syncPrefs.getString("sync_code", "") ?: "") }
            Text("同步码（换手机恢复时输入同一串，妥善保存）", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
            OutlinedTextField(value = syncCodeText, onValueChange = { syncCodeText = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp), placeholder = { Text("上传后自动生成") })
            OutlinedButton(onClick = {
                if (syncCodeText.isNotBlank()) syncPrefs.edit().putString("sync_code", syncCodeText.trim()).apply()
            }, modifier = Modifier.fillMaxWidth()) { Text("保存同步码") }
            val shareContext = LocalContext.current
            OutlinedButton(onClick = {
                if (syncCodeText.isNotBlank()) {
                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, "查寝排班助手同步码：" + syncCodeText)
                    }
                    shareContext.startActivity(android.content.Intent.createChooser(intent, "分享同步码给协作者"))
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("分享同步码（多人协作）") }
            var autoSync by remember { mutableStateOf(syncPrefs.getBoolean("auto_sync", false)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("自动云同步", fontWeight = FontWeight.SemiBold)
                    Text("打开 App 时自动上传最新数据。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                }
                ElasticSwitch(checked = autoSync, onCheckedChange = { autoSync = it; syncPrefs.edit().putBoolean("auto_sync", it).apply() })
            }
            if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            val versionContext = LocalContext.current
            val versionName = remember { runCatching { versionContext.packageManager.getPackageInfo(versionContext.packageName, 0).versionName }.getOrNull() ?: "" }
            Text("查寝排班助手 v$versionName", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                runCatching { versionContext.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/LBloveWYJ/CheckDormApp/releases"))) }
            }, modifier = Modifier.fillMaxWidth()) { Text("检查更新") }
            Text("主题皮肤", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("蓝色" to Color(0xFF2F7CF6), "绿色" to Color(0xFF34C759), "橙色" to Color(0xFFFF9500), "紫色" to Color(0xFFAF52DE), "粉色" to Color(0xFFFF2D55)).forEach { (label, color) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(color).clickable {
                            ThemeAccent.color = color
                            versionContext.getSharedPreferences("checkdorm_prefs", android.content.Context.MODE_PRIVATE).edit().putInt("theme_accent", color.value.toInt()).apply()
                        })
                        Text(label, style = MaterialTheme.typography.labelSmall, color = AppleSecondary)
                    }
                }
            }
            val holidayPrefs = versionContext.getSharedPreferences("checkdorm_prefs", android.content.Context.MODE_PRIVATE)
            var holidayMode by remember { mutableStateOf(holidayPrefs.getBoolean("holiday_mode", false)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("节假日模式", fontWeight = FontWeight.SemiBold)
                    Text("开启后首页显示假期提示，生成排班前会提醒确认。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                }
                ElasticSwitch(checked = holidayMode, onCheckedChange = { holidayMode = it; holidayPrefs.edit().putBoolean("holiday_mode", it).apply() })
            }
            val crashFile = java.io.File(versionContext.filesDir, "crash-log.txt")
            if (crashFile.exists()) {
                OutlinedButton(onClick = {
                    runCatching {
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, crashFile.readText())
                            putExtra(android.content.Intent.EXTRA_SUBJECT, "查寝排班助手崩溃日志")
                        }
                        versionContext.startActivity(android.content.Intent.createChooser(intent, "分享崩溃日志"))
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("分享崩溃日志") }
            }
        }
        SoftCard {
            SectionTitle(Icons.Default.Warning, "异常记录")
            val anomalyPrefs = LocalContext.current.getSharedPreferences("checkdorm_prefs", android.content.Context.MODE_PRIVATE)
            var anomalyText by remember { mutableStateOf("") }
            var anomalies by remember { mutableStateOf(anomalyPrefs.getString("anomalies", "") ?: "") }
            OutlinedTextField(value = anomalyText, onValueChange = { anomalyText = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("记一条异常，如：3号楼晚归2人") }, shape = RoundedCornerShape(14.dp))
            Button(onClick = {
                if (anomalyText.isNotBlank()) {
                    val entry = java.time.LocalDate.now().toString() + " " + anomalyText.trim()
                    anomalies = if (anomalies.isBlank()) entry else entry + "\n" + anomalies
                    anomalyPrefs.edit().putString("anomalies", anomalies).apply()
                    anomalyText = ""
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("添加异常记录") }
            if (anomalies.isBlank()) Text("暂无异常记录。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            else anomalies.lines().take(10).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        SoftCard {
            SectionTitle(Icons.Default.CalendarMonth, "日历订阅")
            Text("导出 .ics 文件，导入手机日历后查寝安排会出现在日历里。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
            val icsContext = LocalContext.current
            OutlinedButton(onClick = {
                runCatching {
                    val sb = StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//CheckDorm//CN\r\n")
                    assignments.filter { it.status == "已安排" }.forEach { a ->
                        val d = a.date.replace("-", "")
                        sb.append("BEGIN:VEVENT\r\nUID:checkdorm-" + a.id + "@local\r\nDTSTART:" + d + "T210000\r\nDTEND:" + d + "T220000\r\nSUMMARY:查寝 " + a.memberName + " " + a.buildingName + " " + a.floor + "层\r\nEND:VEVENT\r\n")
                    }
                    sb.append("END:VCALENDAR\r\n")
                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/calendar"
                        putExtra(android.content.Intent.EXTRA_TEXT, sb.toString())
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "查寝排班日历")
                    }
                    icsContext.startActivity(android.content.Intent.createChooser(intent, "分享日历文件"))
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("导出日历（.ics）") }
        }
        Text("最近查寝任务（点击编辑可调整人员、楼栋和楼层）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("全部", "已安排", "因请假取消").forEach { f ->
                FilterChip(selected = statusFilter == f, onClick = { statusFilter = f }, label = { Text(f) })
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            assignments.filter { statusFilter == "全部" || it.status == statusFilter }.forEach { assignment ->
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AssignmentEditDialog(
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

