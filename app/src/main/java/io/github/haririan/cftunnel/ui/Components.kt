package io.github.haririan.cftunnel.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.haririan.cftunnel.R
import io.github.haririan.cftunnel.core.Phase
import io.github.haririan.cftunnel.ui.theme.Brand
import io.github.haririan.cftunnel.ui.theme.LocalExtra

fun phaseColor(p: Phase): Color = when (p) {
    Phase.CONNECTED -> Brand.Mint
    Phase.STARTING, Phase.RECONNECTING -> Brand.Amber
    Phase.ERROR -> Brand.Rose
    Phase.STOPPED -> Color(0xFF6E7A92)
}

fun phaseLabel(p: Phase): String = when (p) {
    Phase.CONNECTED -> "Connected"
    Phase.STARTING -> "Connecting"
    Phase.RECONNECTING -> "Reconnecting"
    Phase.ERROR -> "Error"
    Phase.STOPPED -> "Stopped"
}

/** Hue-shifted accent for a profile so each tunnel has its own colour. */
fun profileAccent(hue: Int): Color {
    val palette = listOf(Brand.Orange, Brand.Sky, Brand.Violet, Brand.Mint, Brand.Amber, Brand.Rose)
    return palette[((hue / 47) % palette.size + palette.size) % palette.size]
}

@Composable
fun Logo(size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(Brush.linearGradient(listOf(Brand.Amber, Brand.Orange, Brand.Ember))),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_stat_tunnel), null, Modifier.size(size * 0.72f))
    }
}

@Composable
fun GlowCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    onClick: (() -> Unit)? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val x = LocalExtra.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, spring(stiffness = 600f), label = "press")
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .scale(scale)
            .clip(shape)
            .background(
                if (accent != null) Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.16f * x.glow), x.card, x.card),
                    start = Offset.Zero, end = Offset(900f, 900f),
                ) else Brush.linearGradient(listOf(x.card, x.card))
            )
            .border(1.dp, if (accent != null) accent.copy(alpha = 0.28f) else x.stroke, shape)
            .then(if (onClick != null) Modifier.clickable(src, null, onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

/** Animated status orb: breathing rings while connecting, steady glow when connected. */
@Composable
fun StatusOrb(phase: Phase, size: Dp = 132.dp, modifier: Modifier = Modifier, content: @Composable () -> Unit = {}) {
    val color by animateColorAsState(phaseColor(phase), tween(600), label = "orbColor")
    val t = rememberInfiniteTransition(label = "orb")
    val fast = phase == Phase.STARTING || phase == Phase.RECONNECTING
    val ring by t.animateFloat(0f, 1f, infiniteRepeatable(tween(if (fast) 1400 else 2600, easing = LinearEasing)), label = "ring")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(if (fast) 1200 else 9000, easing = LinearEasing)), label = "spin")
    val breathe by t.animateFloat(0.92f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val active = phase != Phase.STOPPED
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2
            if (active) {
                for (k in 0..1) {
                    val p = (ring + k * 0.5f) % 1f
                    drawCircle(color.copy(alpha = (1f - p) * 0.35f), radius = r * (0.55f + 0.45f * p), style = Stroke(2.dp.toPx()))
                }
            }
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = if (active) 0.45f else 0.15f), Color.Transparent), center, r * 0.8f), r * 0.8f)
            drawCircle(color.copy(alpha = 0.18f), r * 0.56f * breathe)
            drawArc(
                brush = Brush.sweepGradient(listOf(Color.Transparent, color, Color.Transparent)),
                startAngle = spin, sweepAngle = if (fast) 120f else 360f, useCenter = false,
                topLeft = Offset(center.x - r * 0.62f, center.y - r * 0.62f),
                size = androidx.compose.ui.geometry.Size(r * 1.24f, r * 1.24f),
                style = Stroke(3.dp.toPx()), alpha = if (active) 1f else 0.35f,
            )
            drawCircle(Brush.linearGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.65f)),
                Offset(center.x - r, center.y - r), Offset(center.x + r, center.y + r)), r * 0.48f)
        }
        content()
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp, pulse: Boolean = false) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = if (pulse) a else 1f)))
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.clip(CircleShape).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(13.dp)); Spacer(Modifier.width(5.dp)) }
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, color = LocalExtra.current.textFaint,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalExtra.current.textFaint)
    }
}

@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.textDim)
        }
        if (trailing != null) trailing()
        else if (onClick != null) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalExtra.current.textFaint)
    }
}

@Composable
fun SwitchRow(icon: ImageVector, title: String, subtitle: String?, checked: Boolean, tint: Color = MaterialTheme.colorScheme.primary, onChange: (Boolean) -> Unit) {
    SettingRow(icon, title, subtitle, tint, onClick = { onChange(!checked) }) {
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary))
    }
}

@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val x = LocalExtra.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(x.cardHi).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (v, label) ->
            val sel = v == selected
            val bg by animateColorAsState(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent, tween(250), label = "seg")
            val fg by animateColorAsState(if (sel) Color.White else x.textDim, tween(250), label = "segfg")
            Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(bg).clickable { onSelect(v) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center) {
                Text(label, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
fun Expandable(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) { content() }
}

@Composable
fun Banner(text: String, color: Color, icon: ImageVector, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Spacer(Modifier.width(8.dp))
            Text(action, color = color, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(6.dp))
        }
    }
}

fun fmtDuration(ms: Long): String {
    val s = ms / 1000
    val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60; val sec = s % 60
    return when {
        d > 0 -> "${d}d ${h}h"
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${sec}s"
        else -> "${sec}s"
    }
}

@Suppress("unused") private val keepHeight = Modifier.height(0.dp)
