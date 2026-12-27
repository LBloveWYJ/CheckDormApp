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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lblovewyj.checkdorm.data.*
import com.lblovewyj.checkdorm.scheduling.Scheduler
import kotlinx.coroutines.delay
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp


// Ink-green paper material (chosen 2026-12-27): warm paper, deep ink green,
// seal red used once per page as a stamp. No blue, no purple, no gradients.
internal object ThemeAccent { var color by mutableStateOf(Color(0xFF17452F)) }
internal val AppleBlue: Color get() = ThemeAccent.color
internal val InkGreen = Color(0xFF17452F)
internal val InkGreenDeep = Color(0xFF0E3524)
internal val Paper = Color(0xFFF4EFE0)
internal val PaperCard = Color(0xFFFFFBF0)
internal val PaperLine = Color(0xFFD9DCC6)
internal val SealRed = Color(0xFFB3402E)
internal val AppleBackground = Paper
internal val AppleSecondary = Color(0xFF6E7563)
internal val SerifFamily = FontFamily.Serif


internal object ScrollStateHolder { var value by mutableIntStateOf(0) }

/**
 * Unified motion tokens (elastic micro-interactions, restrained):
 * press squashes then springs back with a small overshoot, entrances and page
 * moves go fast-then-slow, secondary elements follow half a beat late.
 */
internal object MotionTokens {
    /** Fast start, gentle landing (page slides, card entrances). */
    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    /** Elastic curve with overshoot, for tween-based pops. */
    val ElasticOut = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    /** Button press/release: noticeable rebound, overshoot stays small. */
    val PressSpring: AnimationSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 420f)
    /** Selected icon / checkbox pop. */
    val BounceSpring: AnimationSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 380f)
    /** Indicator travel: settles without wobbling. */
    val SettleSpring: AnimationSpec<Float> = spring(dampingRatio = 0.72f, stiffness = 420f)
    /** Indicator stretch while dragging. */
    val StretchSpring: AnimationSpec<Float> = spring(dampingRatio = 0.6f, stiffness = 300f)
    /** Card entrance fade/rise. */
    val EnterTween: TweenSpec<Float> = tween(durationMillis = 320, easing = EaseOut)
    const val PageTweenMillis = 340
    const val StaggerStepMillis = 45
}

/** Hands out increasing entrance delays to cards inside one ScreenColumn. */
private class EntranceCounter { var next = 0 }
private val LocalEntranceCounter = compositionLocalOf<EntranceCounter?> { null }

/**
 * One-shot staggered entrance: fade in while rising 14dp, delayed by
 * [explicitDelayMillis] or by composition order inside a ScreenColumn
 * (45ms steps, capped). rememberSaveable keeps `shown` across tab switches
 * and list recycling, so the animation does not replay on recomposition.
 */
@Composable
private fun Modifier.cardEntrance(explicitDelayMillis: Int?): Modifier {
    val counter = LocalEntranceCounter.current
    val delayMillis = remember {
        explicitDelayMillis
            ?: ((counter?.next?.also { counter.next = it + 1 } ?: 0)
                .coerceAtMost(7) * MotionTokens.StaggerStepMillis)
    }
    var shown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!shown) {
            if (delayMillis > 0) delay(delayMillis.toLong())
            shown = true
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = MotionTokens.EnterTween,
        label = "cardEntrance"
    )
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 14.dp.toPx()
    }
}

/** Elastic pop whenever [trigger] flips (checkbox / switch toggles). */
@Composable
private fun Modifier.elasticPulse(trigger: Boolean): Modifier {
    val scale = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
        } else {
            scale.snapTo(0.82f)
            scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f))
        }
    }
    return this.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun ElasticCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Checkbox(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier.elasticPulse(checked), colors = CheckboxDefaults.colors(checkedColor = InkGreen, checkmarkColor = PaperCard))
}

@Composable
internal fun ElasticSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = modifier.elasticPulse(checked), colors = SwitchDefaults.colors(checkedThumbColor = PaperCard, checkedTrackColor = InkGreen))
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scrollState = rememberScrollState()
    val entranceCounter = remember { EntranceCounter() }
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.LocalOverscrollConfiguration provides androidx.compose.foundation.OverscrollConfiguration(glowColor = Color.Transparent, drawPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)), LocalEntranceCounter provides entranceCounter) {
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
    val scale by animateFloatAsState(1f - shrink * 0.22f, MotionTokens.SettleSpring, label = "titleScale")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.scale(scale)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, fontFamily = SerifFamily, fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, color = InkGreen)
            // One red seal stamp per page, like the mockup.
            Surface(color = SealRed, shape = RoundedCornerShape(6.dp)) {
                Text(title.take(1), color = PaperCard, fontFamily = SerifFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
            }
        }
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = AppleSecondary)
    }
}

@Composable
internal fun SectionTitle(icon: ImageVector, title: String, tint: Color = AppleBlue) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(9.dp).background(InkGreen, RoundedCornerShape(2.dp)))
        Icon(icon, contentDescription = null, tint = InkGreen, modifier = Modifier.size(20.dp))
        Text(title, fontFamily = SerifFamily, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = InkGreen)
    }
}

// Restrained, desaturated tones (no purple/pink, no neon) for avatar initials.
private val AvatarPalette = listOf(
    Color(0xFF17452F), Color(0xFF3E6B4F), Color(0xFF7A6A3A), Color(0xFF2F5D50),
    Color(0xFF8A5A44), Color(0xFF556B2F), Color(0xFF6B7F5E), Color(0xFF4A5548)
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
internal fun SoftCard(entranceDelayMillis: Int? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.cardEntrance(entranceDelayMillis),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, PaperLine),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
    }
}

@Composable
internal fun StatCard(value: String, label: String, modifier: Modifier = Modifier, entranceDelayMillis: Int? = null) {
    Card(modifier.cardEntrance(entranceDelayMillis), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = PaperCard), border = BorderStroke(1.dp, PaperLine), elevation = CardDefaults.cardElevation(0.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(value, fontFamily = SerifFamily, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, color = InkGreen)
            Text(label, style = MaterialTheme.typography.labelMedium, color = AppleSecondary)
        }
    }
}

@Composable
internal fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Press squashes flat (wider, shorter); release springs back with a small overshoot.
    val scaleX by animateFloatAsState(if (pressed) 1.02f else 1f, MotionTokens.PressSpring, label = "buttonScaleX")
    val scaleY by animateFloatAsState(if (pressed) 0.94f else 1f, MotionTokens.PressSpring, label = "buttonScaleY")
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().height(54.dp).graphicsLayer { this.scaleX = scaleX; this.scaleY = scaleY },
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = InkGreenDeep, contentColor = PaperCard)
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
    val animated by animateFloatAsState(target, MotionTokens.SettleSpring, label = "tabIndicator")
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(68.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(InkGreenDeep)
            .border(1.dp, InkGreen, RoundedCornerShape(999.dp))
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
        val animatedStretch by animateFloatAsState(stretch, MotionTokens.StretchSpring, label = "tabStretch")
        Box(
            Modifier.offset(x = itemWidth * animated + 4.dp, y = 6.dp)
                .width((itemWidth - 8.dp) * animatedStretch).height(56.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(PaperCard.copy(alpha = 0.20f))
        )
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val selected = (if (dragIndex >= 0f) dragIndex.toInt() else tab) == i
                val iconScale by animateFloatAsState(if (selected) 1.14f else 1f, MotionTokens.BounceSpring, label = "tabIconScale")
                val labelScale by animateFloatAsState(
                    targetValue = if (selected) 1.06f else 1f,
                    animationSpec = tween(durationMillis = 240, delayMillis = if (selected) 70 else 0, easing = MotionTokens.EaseOut),
                    label = "tabLabelScale"
                )
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTab(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(icons[i], contentDescription = label, tint = if (selected) PaperCard else PaperCard.copy(alpha = 0.55f), modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                    Spacer(Modifier.height(3.dp))
                    Text(label, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = if (selected) PaperCard else PaperCard.copy(alpha = 0.55f), modifier = Modifier.graphicsLayer { scaleX = labelScale; scaleY = labelScale })
                }
            }
        }
    }
}
