@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
import androidx.compose.foundation.border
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
internal fun HomeScreen(
    modifier: Modifier, members: List<Member>, buildings: List<Building>, todayAssignments: List<Assignment>, todayRests: List<RestRecord>,
    message: String, selectedBuildingIds: Set<Long>, onToggleBuilding: (Long) -> Unit, inspectionMode: Boolean, onInspectionMode: (Boolean) -> Unit, onGenerate: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 56.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { PageHeading("今日查寝", "${LocalDate.now()} · 本周排班概览") }
        item {
            // Hero: today's on-duty count as one huge serif number (real data only).
            SoftCard(entranceDelayMillis = 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("今日上岗", style = MaterialTheme.typography.labelLarge, color = AppleSecondary)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("${todayAssignments.map { it.memberId }.distinct().size}", fontFamily = SerifFamily, fontSize = 64.sp, lineHeight = 66.sp, fontWeight = FontWeight.Bold, color = InkGreen)
                            Text(" 人 / 在用 ${members.count { it.active }} 人", color = AppleSecondary, modifier = Modifier.padding(bottom = 10.dp))
                        }
                        Text("楼层任务 ${todayAssignments.size} 项 · 今日轮休 ${todayRests.size} 人", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("${todayAssignments.map { it.buildingName }.distinct().size} 栋楼", fontFamily = SerifFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkGreen)
                        Text("今日覆盖", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                        Text("${buildings.size} 栋", fontFamily = SerifFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkGreen)
                        Text("已配置楼栋", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {
            SoftCard(entranceDelayMillis = 135) {
            SectionTitle(Icons.Default.Tune, "排班模式")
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
                        ElasticCheckbox(checked = b.id in selectedBuildingIds, onCheckedChange = { onToggleBuilding(b.id) })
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
            SoftCard(entranceDelayMillis = 180) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(Icons.Default.Assignment, "今日任务")
                    Spacer(Modifier.weight(1f))
                    Text("${todayAssignments.size} 项", color = AppleSecondary, style = MaterialTheme.typography.labelMedium)
                }
                if (todayAssignments.isEmpty()) Text("暂时还没有排班结果。", color = AppleSecondary)
                else todayAssignments.groupBy { it.buildingName }.toSortedMap().forEach { (buildingName, group) ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(color = InkGreenDeep, shape = RoundedCornerShape(10.dp)) {
                                Icon(Icons.Default.Apartment, contentDescription = null, tint = PaperCard, modifier = Modifier.padding(7.dp).size(20.dp))
                            }
                            Text(buildingName, fontFamily = SerifFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkGreen, modifier = Modifier.weight(1f))
                            Surface(color = Color(0xFFE9E4CF), shape = RoundedCornerShape(999.dp)) {
                                Text("${group.size} 项", Modifier.padding(horizontal = 11.dp, vertical = 5.dp), color = InkGreen, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.sortedWith(compareBy<Assignment> { it.floor }.thenBy { it.memberName }).forEach { a ->
                                Surface(color = PaperCard, shape = RoundedCornerShape(999.dp), border = BorderStroke(1.dp, InkGreen.copy(alpha = 0.55f))) {
                                    Text("● ${a.memberName} · ${a.floor}层", Modifier.padding(horizontal = 13.dp, vertical = 7.dp), color = InkGreen, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                if (todayAssignments.isNotEmpty()) {
                    val clipboard = LocalClipboardManager.current
                    val haptic = LocalHapticFeedback.current
                    var copied by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = {
                        val text = buildString {
                            appendLine("【查寝排班】${LocalDate.now()}")
                            todayAssignments.sortedWith(compareBy<Assignment> { it.buildingName }.thenBy { it.floor }).forEach { a ->
                                appendLine("${a.buildingName} ${a.floor}层：${a.memberName}")
                            }
                            if (todayRests.isNotEmpty()) appendLine("轮休：${todayRests.joinToString("、") { it.memberName }}")
                        }.trim()
                        clipboard.setText(AnnotatedString(text))
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        copied = true
                    }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (copied) "已复制，去群里粘贴吧" else "一键复制排班文字")
                    }
                    val imageContext = LocalContext.current
                    OutlinedButton(onClick = {
                        runCatching {
                            val lines = mutableListOf("查寝排班 " + LocalDate.now())
                            todayAssignments.sortedWith(compareBy<Assignment> { it.buildingName }.thenBy { it.floor })
                                .groupBy { it.buildingName to it.floor }
                                .forEach { (key, group) ->
                                    lines.add(key.first + " " + key.second + "层：" + group.joinToString("、") { it.memberName })
                                }
                            if (todayRests.isNotEmpty()) {
                                val restNames = todayRests.map { it.memberName }
                                restNames.chunked(4).forEachIndexed { idx, chunk ->
                                    lines.add((if (idx == 0) "轮休：" else "　　　") + chunk.joinToString("、"))
                                }
                            }
                            val width = 900
                            val height = 160 + lines.size * 72
                            val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
                            val canvas = android.graphics.Canvas(bitmap)
                            canvas.drawColor(android.graphics.Color.rgb(244,239,224))
                            val titlePaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(14,53,36); textSize = 52f; isFakeBoldText = true }
                            val bodyPaint = android.graphics.Paint().apply { color = android.graphics.Color.rgb(74,85,72); textSize = 40f }
                            lines.forEachIndexed { i, line ->
                                canvas.drawText(line, 60f, 100f + i * 72f, if (i == 0) titlePaint else bodyPaint)
                            }
                            val file = java.io.File(imageContext.cacheDir, "schedule.png")
                            java.io.FileOutputStream(file).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                            val uri = androidx.core.content.FileProvider.getUriForFile(imageContext, imageContext.packageName + ".fileprovider", file)
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            imageContext.startActivity(android.content.Intent.createChooser(intent, "分享排班图片"))
                        }
                    }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                        Text("生成排班图片分享")
                    }
                }
                if (todayRests.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Text("今日轮休 · ${todayRests.size} 人", fontFamily = SerifFamily, fontWeight = FontWeight.Bold, color = InkGreen)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        todayRests.forEach { r ->
                            Surface(color = Color(0xFFE9E4CF), shape = RoundedCornerShape(999.dp)) {
                                Text(r.memberName, Modifier.padding(horizontal = 13.dp, vertical = 7.dp), color = AppleSecondary, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
