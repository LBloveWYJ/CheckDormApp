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
internal fun LeaveScreen(modifier: Modifier, members: List<Member>, leaves: List<LeavePeriod>, memberId: String, onMember: (String) -> Unit, start: String, onStart: (String) -> Unit, end: String, onEnd: (String) -> Unit, message: String, onSave: () -> Unit, onDelete: (LeavePeriod) -> Unit) {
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

