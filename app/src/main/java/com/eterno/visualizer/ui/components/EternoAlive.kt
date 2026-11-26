package com.eterno.visualizer.ui.components

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoIcons
import com.eterno.visualizer.ui.theme.EternoMotion
import com.eterno.visualizer.ui.theme.EternoRadius
import com.eterno.visualizer.ui.theme.rememberEternoHaptics
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Item 548 ("UI que respira") and 555 (estados vazios): the shared kit that gives the
 * whole app the Lyrics Studio identity (iris → cyan) and a little life — press feedback
 * with a spring, staggered entrances, breathing accents and illustrated empty states.
 * Every animation goes static when Android's animator scale is 0 (accessibility).
 */
object EternoBrush {
    /**
     * Design 1: the "signature" is now plain amber (solid), no iris → cyan gradient.
     * Kept as a Brush so every component that used it switches in one place.
     */
    val Signature: Brush = SolidColor(EternoColors.Accent)
    /** Card edge when the card is active: a quiet amber line, not a gradient. */
    val Edge: Brush = SolidColor(EternoColors.Accent.copy(alpha = .55f))
    /** Thin top line over bars and docks: plain divider tone. */
    val Hairline: Brush = SolidColor(EternoColors.Divider)
}

/** Pure timing helpers (unit-tested): beat envelope and entrance delays. */
object EternoAliveLogic {
    /** Max items that animate in; later ones (scrolled in) appear at once. */
    const val StaggerLimit = 8
    const val StaggerStepMs = 45L

    fun staggerDelayMs(index: Int): Long? = if (index !in 0 until StaggerLimit) null else index * StaggerStepMs

    /** Kick-like envelope for a beat phase in [0, 1): fast attack, smooth decay. */
    fun beatPulse(phase: Float): Float {
        val p = phase - kotlin.math.floor(phase)
        val attack = .06f
        return if (p < attack) p / attack else kotlin.math.exp(-(p - attack) * 5.5f)
    }
}

/**
 * True when the user turned animations off in Android (accessibility/developer setting).
 * Observed, so toggling "Remove animations" while the app is open takes effect at once
 * instead of only after a restart.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduced by remember { mutableStateOf(readReducedMotion(resolver)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = readReducedMotion(resolver) }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
    }
    return reduced
}

private fun readReducedMotion(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** 0 → 1 → 0 slow breath; fixed at .5 with reduced motion. */
@Composable
fun rememberBreath(periodMs: Int = 2600): State<Float> {
    if (rememberReducedMotion()) return remember { mutableFloatStateOf(.5f) }
    val t = rememberInfiniteTransition(label = "breath")
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = "b")
        .let { raw -> remember(raw) { derivedBreath(raw) } }
}

private fun derivedBreath(raw: State<Float>): State<Float> = object : State<Float> {
    override val value: Float get() = .5f - .5f * cos(raw.value * 2f * PI.toFloat())
}

/** Loops 0 → 1 over [periodMs]; 0 with reduced motion. */
@Composable
fun rememberLoop(periodMs: Int, label: String = "loop"): State<Float> {
    if (rememberReducedMotion()) return remember { mutableFloatStateOf(0f) }
    val t = rememberInfiniteTransition(label = label)
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing)), label = label)
}

/**
 * Clickable that "breathes": shrinks a little while pressed and springs back.
 * [haptic] adds the light tick (chips, tabs); cards stay silent.
 */
fun Modifier.pressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    shape: Shape? = null,
    haptic: Boolean = false,
    pressedScale: Float = .965f,
    onClickLabel: String? = null,
    role: Role? = null,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduced = rememberReducedMotion()
    val scale by animateFloatAsState(if (pressed && !reduced) pressedScale else 1f,
        spring(dampingRatio = .5f, stiffness = 700f), label = "press")
    val haptics = rememberEternoHaptics()
    this.graphicsLayer { scaleX = scale; scaleY = scale }
        .then(if (shape != null) Modifier.clip(shape) else Modifier)
        .clickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled,
            onClickLabel = onClickLabel, role = role) {
            if (haptic) haptics.tick()
            onClick()
        }
}

/** Fades and lifts in once, staggered by [index] (the first [EternoAliveLogic.StaggerLimit] only). */
fun Modifier.enterStagger(index: Int): Modifier = composed {
    val reduced = rememberReducedMotion()
    val delayMs = EternoAliveLogic.staggerDelayMs(index)
    val progress = remember { Animatable(if (reduced || delayMs == null) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f && delayMs != null) {
            delay(delayMs)
            progress.animateTo(1f, tween(EternoMotion.SlowMs, easing = EternoMotion.Emphasized))
        }
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 16.dp.toPx()
    }
}

/** Card with the tonal surface; [glowing] swaps the border for the iris → cyan edge. */
@Composable
fun GlowCard(
    modifier: Modifier = Modifier,
    glowing: Boolean = false,
    shape: Shape = RoundedCornerShape(EternoRadius.Large),
    color: Color = EternoColors.Card,
    content: @Composable () -> Unit,
) {
    Surface(modifier, shape = shape, color = color,
        border = BorderStroke(1.dp, if (glowing) EternoBrush.Edge else SolidColor(EternoColors.Border)),
        content = content)
}

/** Text painted with the brand signature. */
@Composable
fun SignatureText(text: String, fontSize: androidx.compose.ui.unit.TextUnit, modifier: Modifier = Modifier,
                  fontWeight: FontWeight = FontWeight.Bold, lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified) {
    Text(text, modifier, fontSize = fontSize, fontWeight = fontWeight, lineHeight = lineHeight,
        color = EternoColors.Accent)
}

/** The main action: iris → cyan fill, dark ink, springy press. */
@Composable
fun SignatureButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                    icon: ImageVector? = null, height: Dp = 56.dp) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.height(height).pressable(onClick, shape = shape, haptic = true, role = Role.Button)
        .background(EternoBrush.Signature, shape), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 18.dp)) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = EternoColors.OnAccent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, color = EternoColors.OnAccent, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Secondary action: outlined, same height and press. */
@Composable
fun GhostButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                icon: ImageVector? = null, height: Dp = 50.dp) {
    val shape = RoundedCornerShape(16.dp)
    Surface(modifier.height(height).pressable(onClick, shape = shape, role = Role.Button), shape = shape,
        color = Color.Transparent, border = BorderStroke(1.dp, EternoColors.Border)) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = EternoColors.Text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, color = EternoColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        }
    }
}

/** Filter/option chip with the Lyrics Studio look (selected = gradient edge). */
@Composable
fun EternoChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    // 36 dp to the eye, 48 dp to the finger (Material minimum touch target).
    Box(modifier.height(48.dp).pressable(onClick, haptic = true, role = Role.Tab), contentAlignment = Alignment.Center) {
        Surface(Modifier.height(36.dp), shape = shape,
            color = if (selected) EternoColors.Selected else EternoColors.Surface,
            border = BorderStroke(1.dp, if (selected) EternoBrush.Signature else SolidColor(EternoColors.Border))) {
            Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (selected) EternoColors.AccentSoft else EternoColors.Text, fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

/** Rounded square with the gradient and an icon (studio badges, card headers). */
@Composable
fun SignatureBadge(icon: ImageVector, size: Dp = 40.dp, filled: Boolean = false) {
    val shape = RoundedCornerShape(size * .3f)
    Box(Modifier.size(size).clip(shape)
        .then(if (filled) Modifier.background(EternoBrush.Signature) else Modifier.background(EternoColors.Selected)),
        contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = if (filled) EternoColors.OnAccent else EternoColors.AccentSoft,
            modifier = Modifier.size(size * .55f))
    }
}

/** A few bars dancing: shows that something is playing (cyan = audio). Static when not [active]. */
@Composable
fun LiveBars(active: Boolean, modifier: Modifier = Modifier, bars: Int = 4, color: Color = EternoColors.Live) {
    val loop by rememberLoop(1400, "liveBars")
    Row(modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        repeat(bars) { i ->
            val h = if (active) .25f + .75f * (.5f + .5f * sin((loop * 2f * PI.toFloat()) * (1f + i * .37f) + i * 1.7f))
                else .3f + .12f * i
            Box(Modifier.width(3.dp).fillMaxHeight(h.coerceIn(.15f, 1f)).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

/** Progress bar with the gradient fill and a light sweep while running. */
@Composable
fun SignatureProgress(fraction: Float, modifier: Modifier = Modifier) {
    val sweep by rememberLoop(1600, "sweep")
    val reduced = rememberReducedMotion()
    Box(modifier.height(8.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(EternoColors.Track)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp))
            .background(EternoBrush.Signature))
        if (!reduced && fraction in .001f..0.999f) Canvas(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))) {
            val x = sweep * (size.width + 80f) - 40f
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .35f), Color.Transparent),
                startX = x - 40f, endX = x + 40f))
        }
    }
}

enum class EmptyArt(val icon: ImageVector) {
    PROJECTS(EternoIcons.Projects), EXPORTS(EternoIcons.Export), MUSIC(EternoIcons.Music), SEARCH(EternoIcons.Search),
}

/**
 * Item 555: an empty screen that still feels alive — breathing rings in the brand
 * gradient, two orbiting dots (iris and cyan), the area's icon in the middle.
 */
@Composable
fun EternoEmptyState(
    art: EmptyArt, title: String, body: String,
    modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        EmptyIllustration(art, Modifier.size(150.dp))
        Text(title, color = EternoColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(body, color = EternoColors.Muted, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            SignatureButton(action, onAction, Modifier.fillMaxWidth(), height = 50.dp)
        }
        content?.invoke(this)
    }
}

@Composable
private fun EmptyIllustration(art: EmptyArt, modifier: Modifier) {
    val breath by rememberBreath(3200)
    val orbit by rememberLoop(7000, "orbit")
    val accent = EternoColors.Accent; val live = EternoColors.Live; val soft = EternoColors.AccentSoft
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSizeCompat()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = .16f + .10f * breath), Color.Transparent), c, r), r, c)
            for (i in 0..2) {
                val rr = r * (.42f + .2f * i + .03f * breath)
                drawCircle(Brush.sweepGradient(listOf(accent.copy(alpha = .55f - .15f * i), live.copy(alpha = .35f - .1f * i),
                    accent.copy(alpha = .55f - .15f * i)), c), rr, c, style = Stroke(1.2.dp.toPx()))
            }
            val a1 = orbit * 2f * PI.toFloat()
            val r1 = r * .82f
            drawCircle(live, 3.5.dp.toPx(), Offset(c.x + cos(a1) * r1, c.y + sin(a1) * r1))
            val a2 = -a1 * 1.4f + 2f
            val r2 = r * .62f
            drawCircle(accent, 3.dp.toPx(), Offset(c.x + cos(a2) * r2, c.y + sin(a2) * r2))
            drawCircle(EternoColors.Surface, r * .34f, c)
            drawCircle(soft.copy(alpha = .5f), r * .34f, c, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
        }
        Icon(art.icon, contentDescription = null, tint = EternoColors.AccentSoft, modifier = Modifier.size(34.dp))
    }
}

/** BoxScope-free fill for the canvas inside the illustration box. */
private fun Modifier.matchParentSizeCompat(): Modifier = this.fillMaxWidth().fillMaxHeight()

/** Slider look shared by every editor (same as the Lyrics Studio). */
@Composable
fun eternoSliderColors(): androidx.compose.material3.SliderColors = androidx.compose.material3.SliderDefaults.colors(
    thumbColor = EternoColors.AccentSoft, activeTrackColor = EternoColors.Accent, inactiveTrackColor = EternoColors.Border,
    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)

/** Switch look shared by every editor (same as the Lyrics Studio). */
@Composable
fun eternoSwitchColors(): androidx.compose.material3.SwitchColors = androidx.compose.material3.SwitchDefaults.colors(
    checkedThumbColor = EternoColors.OnAccent, checkedTrackColor = EternoColors.Accent, checkedBorderColor = EternoColors.Accent,
    uncheckedThumbColor = EternoColors.Muted, uncheckedTrackColor = EternoColors.Surface, uncheckedBorderColor = EternoColors.Border)

/**
 * Interactive 2D Studio XY Pad (Estúdio Noturno tokens only): lets the creator
 * sculpt Energy (X) and Chaos/Distortion (Y) with a single drag or tap.
 */
@Composable
fun StudioXyPad(
    x: Float,
    y: Float,
    xRange: ClosedFloatingPointRange<Float> = 0.2f..2f,
    yRange: ClosedFloatingPointRange<Float> = 0f..2f,
    xLabel: String = "Energia",
    yLabel: String = "Caos",
    onChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nx = ((x - xRange.start) / (xRange.endInclusive - xRange.start)).coerceIn(0f, 1f)
    val ny = 1f - ((y - yRange.start) / (yRange.endInclusive - yRange.start)).coerceIn(0f, 1f)
    val accent = EternoColors.Accent
    val live = EternoColors.Live
    val grid = EternoColors.Border
    val bg = EternoColors.Background
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    fun emit(px: Float, py: Float, w: Float, h: Float) {
        if (w <= 1f || h <= 1f) return
        val fx = (px / w).coerceIn(0f, 1f)
        val fy = (1f - py / h).coerceIn(0f, 1f)
        onChange(
            xRange.start + fx * (xRange.endInclusive - xRange.start),
            yRange.start + fy * (yRange.endInclusive - yRange.start)
        )
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$xLabel ${(x * 100).toInt()}%", color = EternoColors.Text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("$yLabel ${(y * 100).toInt()}%", color = EternoColors.Live, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Box(
            Modifier.fillMaxWidth().height(132.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .pointerInput(xRange, yRange) {
                    detectTapGestures { offset ->
                        haptics.tick()
                        emit(offset.x, offset.y, size.width.toFloat(), size.height.toFloat())
                    }
                }
                .pointerInput(xRange, yRange) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        emit(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
                    }
                }
        ) {
            Canvas(Modifier.matchParentSizeCompat()) {
                val w = size.width; val h = size.height
                for (i in 1..3) {
                    val gx = w * i / 4f
                    val gy = h * i / 4f
                    drawLine(grid.copy(alpha = 0.45f), Offset(gx, 0f), Offset(gx, h), 1.dp.toPx())
                    drawLine(grid.copy(alpha = 0.45f), Offset(0f, gy), Offset(w, gy), 1.dp.toPx())
                }
                val cx = nx * w
                val cy = ny * h
                drawLine(accent.copy(alpha = 0.35f), Offset(cx, 0f), Offset(cx, h), 1.dp.toPx())
                drawLine(live.copy(alpha = 0.35f), Offset(0f, cy), Offset(w, cy), 1.dp.toPx())
                drawCircle(accent.copy(alpha = 0.22f), 20.dp.toPx(), Offset(cx, cy))
                drawCircle(live, 11.dp.toPx(), Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
                drawCircle(accent, 7.dp.toPx(), Offset(cx, cy))
            }
        }
    }
}
