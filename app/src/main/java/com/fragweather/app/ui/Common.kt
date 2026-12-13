package com.fragweather.app.ui

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fragweather.app.data.Perfume
import com.fragweather.app.scoring.ScoreBreakdown
import kotlin.math.roundToInt

/**
 * Frosted-glass card (Figma `.glass-raised`): translucent surface
 * white 88% in Light) over the mist canvas, 1dp hairline border,
 * 22dp radius. Elevation stays 0: M3 tonal elevation at >0dp draws a
 * visible inner seam on translucent containers; the hairline border
 * carries the definition instead (Figma glass shadow is border-led).
 */
@Composable
fun OpaqueCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = scheme.surface.copy(alpha = 0.88f)
        ),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(20.dp)) { content() }
    }
}

/** Mist & Slate CTA container: scheme primary (slate-indigo light / periwinkle dark). */
@Composable
fun jetCtaContainer(): Color = MaterialTheme.colorScheme.primary

/** CTA content colour paired with [jetCtaContainer]. */
@Composable
fun jetCtaContent(): Color = MaterialTheme.colorScheme.onPrimary

/** Primary pill-button colours — slate-indigo in Light, soft periwinkle in Dark. */
@Composable
fun jetCtaButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    containerColor = jetCtaContainer(),
    contentColor = jetCtaContent()
)

/** Figma `.glass` surface (white 78%, 1dp hairline, 28dp) — floating chrome ONLY (search bar, back button). */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surface.copy(alpha = 0.78f))
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = scheme.surface.copy(alpha = 0.78f),
        tonalElevation = 0.dp,
        shadowElevation = 8.dp
    ) {
        content()
    }
}

/** iOS-style search pill: 12.dp radius, subtle tonal fill, clear X when non-empty. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    searching: Boolean,
    searchDescription: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    // Search field spec: distinct soft fill + crisp 1dp border standing out
    // against the #F7F8FC canvas; placeholder/icons in muted slate #5A657D.
    val fieldFill = if (dark) scheme.surfaceVariant else Color(0xFFEEF1F7)
    val fieldBorder = if (dark) scheme.outlineVariant else Color(0xFFCBD5E1)
    val softInk = if (dark) scheme.onSurfaceVariant else Color(0xFF5A657D)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                Icons.Rounded.Search,
                contentDescription = searchDescription,
                tint = softInk
            )
        },
        trailingIcon = {
            when {
                searching -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                value.isNotEmpty() -> IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = softInk)
                }
                else -> Unit
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fieldFill,
            unfocusedContainerColor = fieldFill,
            disabledContainerColor = fieldFill,
            focusedIndicatorColor = fieldBorder,
            unfocusedIndicatorColor = fieldBorder,
            disabledIndicatorColor = fieldBorder,
            focusedTextColor = scheme.onSurface,
            unfocusedTextColor = scheme.onSurface,
            focusedPlaceholderColor = softInk,
            unfocusedPlaceholderColor = softInk,
            cursorColor = scheme.onSurface,
            focusedLeadingIconColor = softInk,
            unfocusedLeadingIconColor = softInk
        )
    )
}

@Composable
fun SectionTitle(title: String, trailing: String? = null) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        if (trailing != null) {
            Text(
                trailing,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(Modifier.height(10.dp))
}

@Composable
fun NoteChip(text: String, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (highlighted) scheme.secondaryContainer else scheme.surface,
        contentColor = if (highlighted) scheme.onSecondaryContainer else scheme.onSurface,
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FlowChips(terms: List<String>, highlighted: Boolean = false) {
    // True wrapping (Figma flex-wrap): chips flow within the available
    // width instead of a fixed 3-per-row chunk that can push a chip's
    // text off-screen (the perceived "blank pill" on Liquid Brun's Top).
    val scheme = MaterialTheme.colorScheme
    if (terms.isEmpty()) {
        Text("None listed", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        return
    }
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        terms.forEach { NoteChip(it, highlighted = highlighted) }
    }
}

/** Figma score tone: fg/bg/ring by value band (>=80 sage, >=65 steel, else slate). */
data class Tone(val fg: Color, val bg: Color, val ring: Color)

@Composable
fun toneFor(value: Int): Tone {
    val dark = isSystemInDarkTheme()
    return when {
        value >= 80 -> Tone(
            fg = if (dark) Color(0xFF7FB8A8) else Color(0xFF2E7D6B),
            bg = Color(0xFF2E7D6B).copy(alpha = 0.10f),
            ring = if (dark) Color(0xFF7FB8A8) else Color(0xFF2E7D6B)
        )
        value >= 65 -> Tone(
            fg = if (dark) Color(0xFF9EB4E8) else Color(0xFF3B5284),
            bg = Color(0xFF3B5284).copy(alpha = 0.09f),
            ring = if (dark) Color(0xFF9EB4E8) else Color(0xFF3B5284)
        )
        else -> Tone(
            fg = if (dark) Color(0xFFAEB8CE) else Color(0xFF5A657D),
            bg = Color(0xFF5A657D).copy(alpha = 0.10f),
            ring = if (dark) Color(0xFFA7B0C4) else Color(0xFF7C869E)
        )
    }
}

/** Value-based suitability ring (Figma `Ring`): tone-colored arc, value% center. */
@Composable
fun ScoreRingValue(
    value: Int?,
    size: Dp = 104.dp,
    modifier: Modifier = Modifier,
    strokeWidth: Dp? = null,
    showLabel: Boolean = false
) {
    val target = ((value ?: 0).coerceIn(0, 100)) / 100f
    // Apple spring (0.82 / 380); reduced-motion guard drops overshoot.
    val context = LocalContext.current
    val reducedMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val animated by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reducedMotion) {
            spring(dampingRatio = 1.0f, stiffness = 380f)
        } else {
            spring(dampingRatio = 0.82f, stiffness = 380f)
        },
        label = "score-ring"
    )
    val tone = toneFor(value ?: 0)
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Suitability ${value ?: 0} percent" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = strokeWidth?.toPx() ?: if (size > 100.dp) 7.dp.toPx() else 4.dp.toPx()
            drawArc(
                color = track,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
            )
            drawArc(
                color = tone.ring,
                startAngle = -90f,
                sweepAngle = 360f * animated.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val numSize = when {
                size >= 96.dp -> 30.sp
                size >= 72.dp -> 20.sp
                else -> 13.sp
            }
            val pctSize = when {
                size >= 96.dp -> 15.sp
                size >= 72.dp -> 11.sp
                else -> 9.sp
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${value ?: "—"}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = numSize,
                        lineHeight = numSize,
                        letterSpacing = (-0.5).sp,
                        fontFeatureSettings = "tnum"
                    )
                )
                if (value != null) {
                    Text(
                        "%",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = pctSize,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (showLabel) {
                Text(
                    "suitability",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp),
                    fontSize = if (size > 84.dp) 11.sp else 8.sp,
                    lineHeight = if (size > 84.dp) 13.sp else 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Breakdown-based ring (back-compat): delegates to [ScoreRingValue]. */
@Composable
fun ScoreRing(
    score: ScoreBreakdown?,
    size: Dp = 132.dp,
    modifier: Modifier = Modifier,
    strokeWidth: Dp? = null,
    showLabel: Boolean = true
) {
    ScoreRingValue(
        value = score?.total,
        size = size,
        modifier = modifier,
        strokeWidth = strokeWidth,
        showLabel = showLabel
    )
}

/** Figma `ScorePill`: tone-tinted "% today" badge. */
@Composable
fun ScoreChip(scorePercent: Int?, modifier: Modifier = Modifier) {
    if (scorePercent == null) return
    val tone = toneFor(scorePercent)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = tone.bg,
        contentColor = tone.fg
    ) {
        Text(
            "$scorePercent% today",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Figma `Chip`: steel-filled when active, translucent white with hairline when not. */
@Composable
fun FwChip(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = modifier
            .height(if (small) 28.dp else 32.dp)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = RoundedCornerShape(50),
        color = if (active) scheme.primary else scheme.surface.copy(alpha = 0.7f),
        contentColor = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
        border = BorderStroke(1.dp, if (active) scheme.primary else scheme.outlineVariant),
        shadowElevation = if (active) 4.dp else 0.dp
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (small) 12.sp else 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1
            )
        }
    }
}

/** Figma `Segmented`: pill track (ink 5%) with sliding white thumb. */
@Composable
fun FwSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    disabledIndices: Set<Int> = emptySet()
) {
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val thumbWidth = (maxWidth - 8.dp) / options.size
        val offset by animateDpAsState(
            thumbWidth * selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)),
            spring(dampingRatio = 0.82f, stiffness = 380f),
            label = "segmented-thumb"
        )
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(scheme.onSurface.copy(alpha = 0.05f))
                .padding(4.dp)
        ) {
            Box(
                Modifier
                    .offset(x = offset)
                    .width(thumbWidth)
                    .height(36.dp)
                    .shadow(2.dp, RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .background(scheme.surface)
            )
            Row(Modifier.fillMaxWidth()) {
                options.forEachIndexed { index, label ->
                    Box(
                        Modifier.weight(1f).height(36.dp).clickable(enabled = index !in disabledIndices) { onSelect(index) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = when {
                                index in disabledIndices -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
                                index == selectedIndex -> scheme.onSurface
                                else -> scheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/** Figma `TypeBadge`: tiny uppercase concentration tag. */
@Composable
fun TypeBadge(text: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.height(20.dp),
        shape = RoundedCornerShape(6.dp),
        color = scheme.onSurface.copy(alpha = 0.03f),
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp)
        ) {
            Text(
                text.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                ),
                color = scheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

/** Figma `Eyebrow`: tracked uppercase micro-label. */
@Composable
fun FwEyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        maxLines = 1
    )
}

@Composable
fun PerfumeRowCard(
    perfume: Perfume,
    scorePercent: Int?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToWardrobe: (() -> Unit)? = null,
    inWardrobe: Boolean = false
) {
    // Tonal card row: 22.dp radius + hairline border (Figma card token) on the mist canvas.
    val haptic = LocalHapticFeedback.current
    // Parse accords once per row (Perfume.accords re-parses on every access).
    val accordTerms = remember(perfume.id, perfume.accordsRaw) { perfume.accords }
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        perfume.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.3).sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(
                            perfume.brand.ifBlank { null },
                            perfume.year?.toString()
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ScoreChip(scorePercent)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = null,
                    tint = Color(0xFFC2953E),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    if (perfume.ratingAvg > 0f) "%.2f".format(perfume.ratingAvg) else "—",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "· ${"%,d".format(perfume.voteCount)} votes",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (accordTerms.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accordTerms.take(3).forEach { term ->
                        NoteChip(term.name)
                    }
                }
            }
            if (onAddToWardrobe != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAddToWardrobe()
                        },
                        enabled = !inWardrobe,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Icon(
                            if (inWardrobe) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (inWardrobe) "In wardrobe" else "Wardrobe",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

fun Float.round1(): String = "${(this * 10).roundToInt() / 10.0}"
fun Color.alphaPercent(p: Float): Color = copy(alpha = p)
