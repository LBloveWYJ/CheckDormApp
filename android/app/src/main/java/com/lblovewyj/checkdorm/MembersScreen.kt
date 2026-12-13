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
import androidx.compose.foundation.combinedClickable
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




@Composable
internal fun MembersScreen(modifier: Modifier, members: List<Member>, assignments: List<Assignment>, rests: List<RestRecord>, leaves: List<LeavePeriod>, name: String, onName: (String) -> Unit, target: String, onTarget: (String) -> Unit, onAdd: () -> Unit, onBulkAdd: (List<Pair<String, Int>>) -> Unit, onDelete: (Member) -> Unit, onHardDelete: (Member) -> Unit, onReactivate: (Member) -> Unit, onUpdateMember: (Member, String, Int) -> Unit) {
    var searchText by remember { mutableStateOf("") }
    var showInactive by remember { mutableStateOf(false) }
    var detailMember by remember { mutableStateOf<Member?>(null) }
    var editingMember by remember { mutableStateOf<Member?>(null) }
    var editingName by remember { mutableStateOf("") }
    var editingTarget by remember { mutableStateOf("5") }
    var confirmingMember by remember { mutableStateOf<Member?>(null) }
    var undoMember by remember { mutableStateOf<Member?>(null) }
    var deletingMember by remember { mutableStateOf<Member?>(null) }
    var showBulkAdd by remember { mutableStateOf(false) }
    var bulkText by remember { mutableStateOf("") }
    val visibleMembers = members.filter { (showInactive || it.active) && (searchText.isBlank() || it.name.contains(searchText.trim(), ignoreCase = true)) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 56.dp, bottom = 140.dp)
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
            val dismissState = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
                if (value == SwipeToDismissBoxValue.EndToStart) {
                    if (m.active) confirmingMember = m
                    false
                } else false
            })
            SwipeToDismissBox(state = dismissState, enableDismissFromStartToEnd = false, backgroundContent = {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f)).padding(end = 20.dp), contentAlignment = Alignment.CenterEnd) {
                    Text("停用", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            }) {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(0.dp), modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { detailMember = m })) {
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
    }


    undoMember?.let { member ->
        AlertDialog(onDismissRequest = { undoMember = null }, title = { Text("已停用 ${member.name}") },
            text = { Text("停用错了可以马上撤销恢复。") },
            confirmButton = { TextButton(onClick = { onReactivate(member); undoMember = null }) { Text("撤销停用") } },
            dismissButton = { TextButton(onClick = { undoMember = null }) { Text("知道了") } })
    }
    if (showBulkAdd) {
        val existingNames = members.map { it.name.trim().lowercase() }.toSet()
        val parsed = bulkText.lines().mapNotNull { line ->
            val parts = line.trim().split(Regex("[,，\\t]"), limit = 2)
            val personName = parts.firstOrNull()?.trim().orEmpty()
            if (personName.isBlank()) null else {
                val count = parts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 5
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
            confirmButton = { TextButton(onClick = { confirmingMember = null; onDelete(member); undoMember = member }) { Text("确认停用") } },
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
