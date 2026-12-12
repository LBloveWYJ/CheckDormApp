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


@Composable
internal fun OrganizationScreen(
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

