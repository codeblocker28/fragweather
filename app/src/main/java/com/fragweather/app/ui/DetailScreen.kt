package com.fragweather.app.ui

import androidx.compose.foundation.background
import com.fragweather.app.data.ConcentrationFamily
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.rememberCoroutineScope
import java.util.Locale
import com.fragweather.app.scoring.OccasionEngine
import com.fragweather.app.scoring.Occasion
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.ScoringEngine
import kotlin.math.roundToInt

@Composable
fun DetailScreen(
    perfume: Perfume,
    backLabel: String = "Back",
    weather: Weather?,
    viewModel: FragWeatherViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSwitchPerfume: (Perfume) -> Unit = {},
    onLayerWith: (Perfume) -> Unit = {}
) {
    val score = remember(perfume.id, weather) {
        if (weather == null) null else viewModel.scoreFor(perfume)
    }
    val calibration by viewModel.communityCalibration.collectAsStateWithLifecycle()
    val occasion = viewModel.selectedOccasion.collectAsStateWithLifecycle().value
    val wardrobe by viewModel.wardrobe.collectAsStateWithLifecycle()
    val inWardrobe = wardrobe.filter { it.perfumeId == perfume.id }
    val accordTerms = remember(perfume.id) { perfume.accords }
    // Real concentration family from perfumes.db (sibling rows, same brand +
    // base name). Format/concentration state is keyed by family identity so
    // switching variants keeps the user's format selection.
    val familyKey = perfume.brand.lowercase() + "|" + ConcentrationFamily.baseKey(perfume.name)
    val family by produceState(initialValue = listOf(perfume), perfume.id) {
        value = viewModel.concentrationFamily(perfume)
    }
    val sprayVariants = family.filter { !it.isAttarProduct }
    val attarVariants = family.filter { it.isAttarProduct }
    val attarAllowed = attarVariants.isNotEmpty()
    val familyLabels = remember(family) { ConcentrationFamily.familyLabels(family) }
    fun labelOf(p: Perfume): String = familyLabels[p.id] ?: ConcentrationFamily.label(p)
    var format by remember(familyKey) {
        mutableStateOf(if (perfume.isAttarProduct) WardrobeFormat.ATTAR else WardrobeFormat.SPRAY)
    }
    var concentration by remember(familyKey, format) {
        mutableStateOf(labelOf(perfume))
    }
    LaunchedEffect(perfume.id, family) { concentration = labelOf(perfume) }
    val occasionFit = remember(perfume.id, format, occasion, weather) {
        weather?.let { viewModel.occasionFitFor(perfume, format == WardrobeFormat.ATTAR) }
    }
    val haptic = LocalHapticFeedback.current

    val savedHere = inWardrobe.any {
        it.wardrobeFormat == format && it.concentration == concentration
    }
    val blended = occasionFit?.let { fit -> score?.let { OccasionEngine.blendedTotal(it.total, fit.fit) } }
    fun toggleSave() {
        // Guard: Attar/Oil only for genuine attar variants in perfumes.db
        // (toggle disabled otherwise; covers legacy/manual state too).
        val effFormat = when {
            format == WardrobeFormat.ATTAR && attarAllowed -> WardrobeFormat.ATTAR
            perfume.isAttarProduct -> WardrobeFormat.ATTAR
            else -> WardrobeFormat.SPRAY
        }
        val effConcentration = labelOf(perfume)
        val existing = inWardrobe.firstOrNull {
            it.wardrobeFormat == effFormat && it.concentration == effConcentration
        }
        if (existing != null) viewModel.removeFromWardrobe(existing)
        else viewModel.addToWardrobe(perfume, effFormat.name, effConcentration)
    }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    var addCardTop by remember { mutableStateOf(0) }

    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Back pill (left) + community rating (right)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp
            ) {
                Row(
                    Modifier.padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.ChevronLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        backLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (perfume.ratingAvg > 0f) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = null,
                        tint = Color(0xFFC2953E),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        "%.2f".format(perfume.ratingAvg),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        "· ${"%,d".format(perfume.voteCount)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Hero card: concentration eyebrow, name, brand/year/perfumer, stat tiles
        OpaqueCard(shape = RoundedCornerShape(28.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    FwEyebrow(concentration)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        perfume.name,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 32.sp,
                            lineHeight = 33.sp,
                            letterSpacing = (-0.96).sp
                        )
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(48.dp)
                ) {
                    // Decorative shortcut only: scrolls to the Add card.
                    // Never adds/removes — wardrobe changes happen solely
                    // through the explicit Add to wardrobe controls below.
                    IconButton(
                        onClick = {
                            scope.launch {
                                scrollState.animateScrollTo((addCardTop - 120).coerceAtLeast(0))
                            }
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Go to Add to wardrobe"
                        }
                    ) {
                        if (format == WardrobeFormat.ATTAR) {
                            Icon(
                                Icons.Rounded.WaterDrop,
                                contentDescription = "Go to Add to wardrobe",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            CanvasMark(Modifier.size(24.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                buildAnnotatedString {
                    append(perfume.brand)
                    perfume.year?.let { append(" · $it") }
                    if (perfume.perfumers.isNotBlank()) {
                        append(" · Perfumer: ")
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                            append(perfume.perfumers)
                        }
                    }
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 18.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            calibration?.badgeFor(perfume)?.let { badge ->
                Spacer(Modifier.height(8.dp))
                TypeBadge(badge)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Longevity", ratingText(perfume.longevityAvg), Modifier.weight(1f))
                StatTile("Sillage", ratingText(perfume.sillageAvg), Modifier.weight(1f))
                StatTile("Day / Night", dayPctText(perfume), Modifier.weight(1f))
            }
        }

        // Suitability card: blended ring, weather + occasion status, bars,
        // occasion chips, green insight callout (no spray/dab counts).
        OpaqueCard(shape = RoundedCornerShape(28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScoreRingValue(
                    value = blended ?: score?.total,
                    size = 104.dp,
                    strokeWidth = 7.dp
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    FwEyebrow("Today’s suitability")
                    Spacer(Modifier.height(6.dp))
                    if (weather == null) {
                        Text(
                            "Waiting for weather…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            "${weather.temperatureC.roundToInt()}° ${weather.weatherLabel.lowercase()} · RealFeel ${weather.apparentTemperatureC.roundToInt()}° · ${weather.humidityPercent}% humidity",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 20.sp,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (occasionFit == null) {
                                "Balanced across occasions"
                            } else {
                                val adj = (blended ?: 0) - (score?.total ?: 0)
                                val sign = when {
                                    adj > 0 -> "+$adj"
                                    adj < 0 -> "−${-adj}"
                                    else -> "±0"
                                }
                                val reason = occasionFit.reason.takeIf { it.isNotBlank() }
                                if (reason != null) {
                                    "${occasion.label} fit $sign pts · $reason"
                                } else {
                                    "${occasion.label} fit $sign pts"
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (score != null) {
                Spacer(Modifier.height(20.dp))
                BreakdownBar("Seasonal Votes", 40, score.seasonal, "When other wearers reach for this scent")
                Spacer(Modifier.height(14.dp))
                BreakdownBar("Heat & Scent Behavior", 35, score.accordPhysics, "How heat affects how strongly it projects")
                Spacer(Modifier.height(14.dp))
                BreakdownBar("Humidity & Wind", 25, score.projection, "How damp or windy air changes its reach")
            }
            Spacer(Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(Occasion.entries, key = { it.name }) { o ->
                    FwChip(label = o.label, active = occasion == o, small = true) {
                        viewModel.setOccasion(o)
                    }
                }
            }
            val insight = occasionFit?.tip?.takeIf { it.isNotBlank() }
                ?: score?.notes?.getOrNull(score.notes.size - 2)
            if (!insight.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.07f)
                ) {
                    Row(Modifier.padding(14.dp)) {
                        Box(
                            Modifier
                                .padding(top = 7.dp)
                                .size(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            insight,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 20.sp
                            )
                        )
                    }
                }
            }
        }

        // Add to wardrobe: segmented format, concentration chips, save button
        OpaqueCard(
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.onGloballyPositioned { addCardTop = it.positionInParent().y.toInt() }
        ) {
            Text(
                "Add to wardrobe",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Format & concentration affect occasion fit.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            FwSegmented(
                options = listOf("Spray", "Attar / Oil"),
                selectedIndex = if (format == WardrobeFormat.ATTAR) 1 else 0,
                onSelect = { idx ->
                    val target = if (idx == 1) WardrobeFormat.ATTAR else WardrobeFormat.SPRAY
                    format = target
                    val pool = if (target == WardrobeFormat.ATTAR) attarVariants else sprayVariants
                    val switchTo = pool.firstOrNull {
                        labelOf(it) == labelOf(perfume)
                    } ?: pool.firstOrNull()
                    if (switchTo != null && switchTo.id != perfume.id) onSwitchPerfume(switchTo)
                },
                disabledIndices = if (attarAllowed) emptySet() else setOf(1)
            )
            Spacer(Modifier.height(12.dp))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // One chip per real variant row in perfumes.db; tapping a
                // chip switches the whole screen to that variant's data.
                val partition = if (format == WardrobeFormat.ATTAR) attarVariants else sprayVariants
                partition.distinctBy { labelOf(it) }.forEach { variant ->
                    val optionLabel = labelOf(variant)
                    FwChip(
                        label = optionLabel,
                        active = optionLabel == labelOf(perfume),
                        small = true
                    ) {
                        if (variant.id != perfume.id) onSwitchPerfume(variant)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (savedHere) {
                // Non-destructive confirm state: already saved with exactly
                // these format/concentration settings, so tapping only
                // confirms (soft haptic) — removal lives exclusively on the
                // explicit trash icon in the saved row below.
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f),
                        contentColor = MaterialTheme.colorScheme.tertiary
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)
                    )
                ) {
                    Text(
                        "Saved in Wardrobe",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                }
            } else {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        toggleSave()
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(50),
                    colors = jetCtaButtonColors()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Save to Wardrobe",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { onLayerWith(perfume) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(50)
            ) {
                Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Layer with this bottle",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            if (inWardrobe.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                inWardrobe.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                "${if (item.wardrobeFormat == WardrobeFormat.ATTAR) "Attar / Oil" else "Spray"} · ${item.concentration}",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                viewModel.removeFromWardrobe(item)
                            }
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove from wardrobe"
                            )
                        }
                    }
                }
            }
        }

        // Main accords + note pyramid (single card, Figma layout)
        OpaqueCard(shape = RoundedCornerShape(28.dp)) {
            Text(
                "Main accords",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            )
            Spacer(Modifier.height(14.dp))
            if (accordTerms.isEmpty()) {
                Text(
                    "No accords listed for this fragrance.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    accordTerms.take(8).forEachIndexed { index, term ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                term.name.replaceFirstChar { it.uppercase() },
                                Modifier.width(84.dp),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(12.dp))
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth((term.score / 100f).coerceIn(0f, 1f))
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            MaterialTheme.colorScheme.primary.copy(
                                                alpha = (1f - index * 0.08f).coerceAtLeast(0.45f)
                                            )
                                        )
                                )
                            }
                        }
                    }
                }
            }

            val noteRows = listOf(
                "Top" to perfume.notesTop,
                "Middle" to perfume.notesMiddle,
                "Base" to perfume.notesBase
            )
            val hasPyramid = noteRows.any { it.second.isNotEmpty() } ||
                (perfume.notesFlatRaw.isNotBlank() && perfume.notesTop.isEmpty())
            if (hasPyramid) {
                Spacer(Modifier.height(24.dp))
                Text(
                    "Note pyramid",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(4.dp))
                val rows = if (perfume.notesTop.isEmpty() && perfume.notesFlatRaw.isNotBlank()) {
                    noteRows + ("Flat" to perfume.notesFlat)
                } else {
                    noteRows
                }
                rows.forEachIndexed { rowIndex, (label, terms) ->
                    if (rowIndex > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    Row(Modifier.padding(vertical = 12.dp)) {
                        Text(
                            label.uppercase(),
                            Modifier.width(56.dp).padding(top = 4.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        // Render-layer guard (defense in depth): never render a
                        // blank pill — drop null/empty/blank (incl. NBSP) names.
                        // Clean note names only: strip zero-width/NBSP chars and
                        // trailing vote-count/decimal suffixes ("· 69", ".47"),
                        // drop anything left empty — no blank pills, no numbers.
                        val labels = terms.take(12).mapNotNull { term ->
                            cleanNoteName(term.name).takeIf { it.isNotEmpty() }
                        }
                        if (labels.isEmpty()) {
                            Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            FlowChips(labels)
                        }
                    }
                }
            }
        }

        if (perfume.description.isNotBlank()) {
            OpaqueCard(shape = RoundedCornerShape(28.dp)) {
                SectionTitle("About")
                Text(
                    perfume.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.035f),
        modifier = modifier
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

internal fun ratingText(avg: Float): String =
    if (avg > 0f) String.format(Locale.US, "%.1f / 5", avg) else "—"

/**
 * Clean note name for the pyramid: removes zero-width/NBSP chars and any
 * trailing vote-count/decimal suffixes ("· 69", ".47", ":33"), leaving the
 * bare note name ("" when nothing usable remains).
 */
internal fun cleanNoteName(raw: String): String {
    var name = raw
        .filterNot { it == ' ' || it == '​' || it == '‌' || it == '‍' || it == '﻿' }
        .trim()
    repeat(3) {
        val stripped = name.replace(Regex("\\s*[·.:\\-]\\s*\\d+(\\.\\d+)?\\s*$"), "").trim()
        if (stripped == name) return@repeat
        name = stripped
    }
    return name.trim().trimEnd('·', '.', '-', ':').trim()
}

internal fun dayPctText(perfume: Perfume): String {
    val total = perfume.day + perfume.night
    if (total <= 0) return "—"
    val dayPct = (perfume.day * 100f / total).roundToInt().coerceIn(0, 100)
    val nightPct = (100 - dayPct).coerceIn(0, 100)
    return "$dayPct% Day – $nightPct% Night"
}

private fun formatOptions() = listOf(WardrobeFormat.SPRAY, WardrobeFormat.ATTAR)

@Composable
private fun BreakdownBar(label: String, weight: Int, value: Int, helper: String) {
    val tone = toneFor(value)
    val animated by animateFloatAsState(
        targetValue = (value / 100f).coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
        label = "breakdown-bar"
    )
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row {
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "($weight%)",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                Text(
                    "$value",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
                Text(
                    "/100",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animated.coerceIn(0f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(tone.ring)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            helper,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}


