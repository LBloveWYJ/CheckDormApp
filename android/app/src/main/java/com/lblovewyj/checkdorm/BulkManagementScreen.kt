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




@Composable
internal fun BulkManagementScreen(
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
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { selectedIds = if (member.id in selectedIds) selectedIds - member.id else selectedIds + member.id }.padding(vertical = 4.dp)) {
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
