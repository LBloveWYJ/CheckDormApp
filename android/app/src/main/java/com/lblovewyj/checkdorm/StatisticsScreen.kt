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




internal data class MemberStatisticsRow(
    val name: String,
    val weeklyTarget: Int,
    val weekCount: Int,
    val totalAssignments: Int,
    val totalRests: Int,
    val active: Boolean
)


@Composable
internal fun StatisticsScreen(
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
            SectionTitle(Icons.Default.BarChart, "本周任务分布")
            val maxCount = (weeklyRows.maxOfOrNull { it.weekCount } ?: 1).coerceAtLeast(1)
            weeklyRows.filter { it.weekCount > 0 }.sortedByDescending { it.weekCount }.take(8).forEach { row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(row.name, modifier = Modifier.width(64.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFEAF1FE))) {
                        Box(Modifier.fillMaxWidth(row.weekCount.toFloat() / maxCount).height(14.dp).clip(RoundedCornerShape(7.dp)).background(AppleBlue))
                    }
                    Text("${row.weekCount}", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
                }
            }
            if (weeklyRows.none { it.weekCount > 0 }) Text("本周还没有安排，生成排班后这里会显示分布。", color = AppleSecondary, style = MaterialTheme.typography.bodySmall)
        }
        SoftCard {
            Text("统计口径", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("查寝任务按楼层分配条数统计；轮休按每条轮休记录统计。同一成员在不同楼层的任务会分别计数。每周从周一开始。", style = MaterialTheme.typography.bodySmall, color = AppleSecondary)
        }
    }
}

