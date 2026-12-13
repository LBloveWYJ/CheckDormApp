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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.foundation.border
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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


internal object ThemeAccent { var color by mutableStateOf(Color(0xFF2F7CF6)) }
internal val AppleBlue: Color get() = ThemeAccent.color
internal val AppleBackground = Color(0xFFF5F6F8)
internal val AppleSecondary = Color(0xFF8A919E)


internal object ScrollStateHolder { var value by mutableIntStateOf(0) }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scrollState = rememberScrollState()
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalOverscrollConfiguration provides androidx.compose.foundation.OverscrollConfiguration(glowColor = Color.Transparent, drawPadding = androidx.compose.foundation.layout.PaddingValues(0.dp))) {
    LaunchedEffect(scrollState.value) { ScrollStateHolder.value = scrollState.value }
    Column(
        modifier = modifier.fillMaxSize()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(start = 18.dp, top = 56.dp, end = 18.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        content = content
    )
    }
}

@Composable
internal fun PageHeading(title: String, subtitle: String) {
    val shrink = (ScrollStateHolder.value / 240f).coerceIn(0f, 1f)
    val scale by animateFloatAsState(1f - shrink * 0.22f, spring(), label = "titleScale")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.scale(scale)) {
        Text(title, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = AppleSecondary)
    }
}

@Composable
internal fun SectionTitle(icon: ImageVector, title: String, tint: Color = AppleBlue) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(color = tint.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp)) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(7.dp).size(18.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private val AvatarPalette = listOf(
    Color(0xFF2F7CF6), Color(0xFF34C759), Color(0xFFFF9500), Color(0xFFAF52DE),
    Color(0xFFFF2D55), Color(0xFF5AC8FA), Color(0xFFFFCC00), Color(0xFF5856D6)
)

@Composable
internal fun MemberAvatar(name: String, modifier: Modifier = Modifier) {
    val color = AvatarPalette[(name.hashCode().mod(AvatarPalette.size))]
    Surface(color = color.copy(alpha = 0.16f), shape = CircleShape, modifier = modifier.size(40.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Text(name.take(1), color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun SoftCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, Color(0xFFECEEF2)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
internal fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    val tints = listOf(Color(0xFFEAF1FE), Color(0xFFE9F8EF), Color(0xFFFFF3E2))
    val tint = tints[(label.hashCode().mod(tints.size))]
    Card(modifier, shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = tint), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)), elevation = CardDefaults.cardElevation(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = AppleBlue)
            Text(label, style = MaterialTheme.typography.labelMedium, color = AppleSecondary)
        }
    }
}

@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(), label = "buttonScale")
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().height(54.dp).scale(scale),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = AppleBlue)
    ) {
        Text(text, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
internal fun NumberField(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    OutlinedTextField(value, onValue, modifier = modifier, label = { Text(label) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), shape = RoundedCornerShape(14.dp))
}

@OptIn(ExperimentalMaterial3Api::class)

@Composable
internal fun DatePickerField(label: String, value: String, onValueChange: (String) -> Unit) {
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

@Composable
internal fun GlassTabBar(tab: Int, onTab: (Int) -> Unit, hazeState: HazeState? = null) {
    val labels = listOf("首页", "人员", "楼栋", "组织", "请假", "记录", "统计")
    val icons = listOf(Icons.Default.Home, Icons.Default.PeopleAlt, Icons.Default.Apartment, Icons.Default.Groups, Icons.Default.EventBusy, Icons.Default.History, Icons.Default.BarChart)
    var dragIndex by remember { mutableFloatStateOf(-1f) }
    val target = if (dragIndex >= 0f) (dragIndex - 0.5f).coerceIn(0f, 6f) else tab.toFloat()
    val animated by animateFloatAsState(target, spring(dampingRatio = 0.72f, stiffness = 420f), label = "tabIndicator")
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(68.dp)
            .clip(RoundedCornerShape(28.dp))
            .then(if (hazeState != null) Modifier.hazeEffect(state = hazeState) { blurRadius = 24.dp; backgroundColor = Color.White.copy(alpha = 0.55f) } else Modifier)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.55f))
            .border(1.dp, Color(0xFFECEEF2), RoundedCornerShape(28.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                        dragIndex = (down.position.x / size.width * 7f).coerceIn(0f, 6.99f)
                        var up = false
                        while (!up) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull()
                            if (change == null || !change.pressed) { up = true }
                            else {
                                dragIndex = (change.position.x / size.width * 7f).coerceIn(0f, 6.99f)
                                change.consume()
                            }
                        }
                        onTab(dragIndex.toInt().coerceIn(0, 6))
                        dragIndex = -1f
                    }
                }
            }
    ) {
        val itemWidth = maxWidth / 7
        val stretch = if (dragIndex >= 0f) 1f + kotlin.math.abs(dragIndex - dragIndex.toInt() - 0.5f) * 0.35f else 1f
        val animatedStretch by animateFloatAsState(stretch, spring(dampingRatio = 0.6f, stiffness = 300f), label = "tabStretch")
        Box(
            Modifier.offset(x = itemWidth * animated + 4.dp, y = 6.dp)
                .width((itemWidth - 8.dp) * animatedStretch).height(56.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0x1F2F7CF6))
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val selected = (if (dragIndex >= 0f) dragIndex.toInt() else tab) == i
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTab(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(icons[i], contentDescription = label, tint = if (selected) AppleBlue else AppleSecondary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(3.dp))
                    Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = if (selected) AppleBlue else AppleSecondary)
                }
            }
        }
    }
}
