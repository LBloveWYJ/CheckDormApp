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
internal fun BuildingsScreen(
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
internal fun BuildingEditDialog(building: Building, onDismiss: () -> Unit, onSave: (Building) -> Unit) {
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

