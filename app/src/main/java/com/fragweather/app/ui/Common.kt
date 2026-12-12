package com.fragweather.app.ui

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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

/** Borderless tonal card — editorial rule: no outlines, separation by surface tone + whitespace. */
@Composable
fun OpaqueCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        // NOTE: Column, not Box — card content emits multiple sibling composables
        // (rows, spacers, buttons) which must stack vertically, not overlap.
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

/** Subtle glassmorphism — floating chrome ONLY (search bar, back button; nav bar is Scaffold chrome). 85% alpha. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.surface.copy(alpha = 0.85f))
            .border(0.5.dp, scheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(28.dp)),
        shape = RoundedCornerShape(28.dp),
        color = scheme.surface.copy(alpha = 0.85f),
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
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder) },
        leadingIcon = {
            Icon(
                Icons.Rounded.Search,
                contentDescription = searchDescription,
                tint = scheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            when {
                searching -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                value.isNotEmpty() -> IconButton(onClick = { onValueChange("") }) {
                    Icon(Icons.Rounded.Clear, contentDescription = "Clear search", tint = scheme.onSurfaceVariant)
                }
                else -> Unit
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = scheme.surfaceVariant,
            unfocusedContainerColor = scheme.surfaceVariant,
            disabledContainerColor = scheme.surfaceVariant,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            focusedTextColor = scheme.onSurface,
            unfocusedTextColor = scheme.onSurface,
            focusedPlaceholderColor = scheme.onSurfaceVariant,
            unfocusedPlaceholderColor = scheme.onSurfaceVariant,
            cursorColor = scheme.onSurface,
            focusedLeadingIconColor = scheme.onSurfaceVariant,
            unfocusedLeadingIconColor = scheme.onSurfaceVariant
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
        color = if (highlighted) scheme.secondaryContainer else scheme.surfaceVariant,
        contentColor = if (highlighted) scheme.onSecondaryContainer else scheme.onSurfaceVariant
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
fun FlowChips(terms: List<String>, highlighted: Boolean = false) {
    // Simple wrapping via FlowRow-like manual chunking would need experimental layout;
    // use a Column of chunked rows (chips are short).
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        terms.chunked(3).forEach { rowTerms ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowTerms.forEach { NoteChip(it, highlighted = highlighted) }
            }
        }
        if (terms.isEmpty()) {
            Text("None listed", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/** Animated daily-suitability ring. Gold arc is one of only three permitted accent uses. */
@Composable
fun ScoreRing(
    score: ScoreBreakdown?,
    size: Dp = 132.dp,
    modifier: Modifier = Modifier,
    strokeWidth: Dp? = null,
    showLabel: Boolean = true
) {
    val target = (score?.total ?: 0) / 100f
    // Apple spring (0.82 / 380); reduced-motion guard drops overshoot (critically damped).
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
    val track = MaterialTheme.colorScheme.surfaceVariant
    // Locked palette: the suitability arc is always Ember (primary role).
    val progressColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Daily suitability ${score?.total ?: 0} percent" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = strokeWidth?.toPx() ?: if (size > 100.dp) 12.dp.toPx() else 8.dp.toPx()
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
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * animated.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val numberSize = when {
                size > 110.dp -> 40.sp
                size > 84.dp -> 24.sp
                else -> if (showLabel) 16.sp else 20.sp
            }
            Text(
                "${score?.total ?: "—"}",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = if (size > 110.dp) FontWeight.Light else FontWeight.SemiBold,
                    fontSize = numberSize,
                    lineHeight = numberSize * 1.1f,
                    letterSpacing = if (size > 110.dp) (-1).sp else 0.sp,
                    fontFeatureSettings = "tnum"
                )
            )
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

@Composable
fun ScoreChip(scorePercent: Int?, modifier: Modifier = Modifier) {
    if (scorePercent == null) return
    val scheme = MaterialTheme.colorScheme
    // Slate pill chip: primary container contrasts on the ice-blue tonal row.
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = scheme.primary,
        contentColor = scheme.onPrimary
    ) {
        Text(
            "$scorePercent% today",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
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
    // Tonal card row: 20.dp ice-blue/periwinkle container on the mist canvas.
    val haptic = LocalHapticFeedback.current
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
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
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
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
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                perfume.mainAccord?.let { accord ->
                    Text(
                        "· $accord",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (perfume.accords.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    perfume.accords.take(3).forEach { term ->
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
