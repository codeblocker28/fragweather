package com.fragweather.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.VerticalDivider
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import com.fragweather.app.scoring.WearFeedbackKeys
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.WardrobeItem
import com.fragweather.app.scoring.Occasion
import com.fragweather.app.scoring.ScoringEngine
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    viewModel: FragWeatherViewModel,
    catalogueReady: Boolean,
    catalogueCount: Long,
    weather: com.fragweather.app.data.Weather?,
    weatherLoading: Boolean,
    locationFallback: Boolean,
    hasLocationPermission: Boolean,
    onUseMyLocation: () -> Unit,
    onRefreshWeather: () -> Unit,
    onPerfumeClick: (com.fragweather.app.data.Perfume) -> Unit,
    onGoToSearch: () -> Unit,
    onGoToWardrobe: () -> Unit,
    onWardrobeItemClick: (WardrobeItem) -> Unit,
    onRemoveWardrobeItem: (WardrobeItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val rankedWardrobe = viewModel.rankedWardrobe.collectAsStateWithLifecycle().value
    val today = LocalDate.now()
    val season = ScoringEngine.seasonFor(today)
    val dateText = today.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault()))
    var showCustomSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }

    var mood by remember { mutableStateOf(MoodFilter.ALL) }
    val occasion = viewModel.selectedOccasion.collectAsStateWithLifecycle().value
    val cityName by viewModel.cityName.collectAsStateWithLifecycle()
    val filteredWardrobe = remember(rankedWardrobe, mood, weather) {
        rankedWardrobe.filter { mood.matches(it, weather) }
    }

    // Wardrobe shelf (#2+) scroll state: always reset to the first card (#2)
    // whenever the mood/occasion filter, list size, or top-ranked bottle
    // changes — otherwise the retained LazyListState keeps its old offset
    // and the shelf appears to open mid-list (e.g. at #7).
    val shelfState = rememberLazyListState()
    LaunchedEffect(
        shelfResetKey(
            mood.label, occasion.label,
            filteredWardrobe.firstOrNull()?.item?.id,
            filteredWardrobe.size
        )
    ) {
        shelfState.scrollToItem(SHELF_START_INDEX)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Figma utility bar: location pill (left) + add button (right);
        // greeting eyebrow/header; labeled MOOD / OCCASION filter rows.
        Column(
            Modifier
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 8.dp)
        ) {
            UtilityBar(
                            cityName = cityName,
                            onLocationTap = onUseMyLocation,
                            onAdd = { showCustomSheet = true },
                            onInfo = { showAboutSheet = true }
                        )
            Spacer(Modifier.height(24.dp))
            FwEyebrow(
                "${today.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US))} · $cityName · ${weather?.temperatureC?.roundToInt()?.let { "$it°" } ?: "—"}"
            )
            Spacer(Modifier.height(6.dp))
            Text(greetingText(), style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(20.dp))
            FilterRow(
                label = "Mood",
                items = MoodFilter.entries.map { it.label },
                selected = mood.label,
                onSelect = { label -> mood = MoodFilter.entries.first { it.label == label } }
            )
            Spacer(Modifier.height(8.dp))
            FilterRow(
                label = "Occasion",
                items = Occasion.entries.map { it.label },
                selected = occasion.label,
                onSelect = { label -> viewModel.setOccasion(Occasion.entries.first { it.label == label }) }
            )
            Spacer(Modifier.height(20.dp))
        }

        Column(
            Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!catalogueReady) {
                OpaqueCard {
                    Column {
                        Text("Preparing fragrance catalogue…", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Copying 140,228 fragrances on first launch. This takes a few seconds once.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
            }

            // Layers 3+4: pastel hero #1, then the horizontal wardrobe shelf.
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Your wardrobe",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.3).sp
                            )
                        )
                        Text(
                            "Ranked for tonight's air",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onGoToWardrobe,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            "See all",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        )
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                when {
                    rankedWardrobe.isEmpty() -> OpaqueCard(shape = RoundedCornerShape(28.dp)) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "No bottles yet",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Search the catalogue or add a custom scent — sprays and attars/oils are ranked here against today's RealFeel and humidity.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onGoToSearch,
                                    modifier = Modifier.weight(1f),
                                    colors = jetCtaButtonColors(),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text("Search catalogue")
                                }
                                OutlinedButton(
                                    onClick = { showCustomSheet = true },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add custom scent")
                                }
                            }
                        }
                    }
                    filteredWardrobe.isEmpty() -> OpaqueCard(shape = RoundedCornerShape(28.dp)) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "Nothing fits this pairing",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                when {
                                    mood != MoodFilter.ALL && occasion != Occasion.ALL ->
                                        "No scent in your wardrobe is tagged ${mood.label} for ${occasion.label}. Try a broader filter."
                                    mood != MoodFilter.ALL ->
                                        "No scent in your wardrobe is tagged ${mood.label}. Try a broader filter."
                                    else ->
                                        "No scent in your wardrobe is tagged for ${occasion.label}. Try a broader filter."
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    mood = MoodFilter.ALL
                                    viewModel.setOccasion(Occasion.ALL)
                                },
                                colors = jetCtaButtonColors(),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text("Reset filters")
                            }
                        }
                    }
                    else -> {
                        val hero = filteredWardrobe.first()
                        HeroBestMatchCard(
                            scored = hero,
                            weather = weather,
                            onClick = { onWardrobeItemClick(hero.item) },
                            onWearFeedback = { rating ->
                                viewModel.recordWearFeedback(
                                    WearFeedbackKeys.bottleKey(hero.item.brand, hero.item.name),
                                    WearFeedbackKeys.familyKey(hero.accordTerms.firstOrNull()),
                                    rating
                                )
                            }
                        )
                        Spacer(Modifier.height(14.dp))
                        LazyRow(state = shelfState, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(filteredWardrobe.drop(1), key = { _, s -> s.item.id }) { idx, scored ->
                                WardrobeSquareCard(
                                    scored = scored,
                                    rank = idx + 2,
                                    onClick = { onWardrobeItemClick(scored.item) },
                                    onRemove = { onRemoveWardrobeItem(scored.item) }
                                )
                            }
                            item {
                                AddDashedCard(onClick = { showCustomSheet = true })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(72.dp))
        }
    }

    if (showAboutSheet) {
        AboutSheet(
            onDismiss = { showAboutSheet = false },
            onResetWearFeedback = { viewModel.resetWearFeedback() }
        )
    }

    if (showCustomSheet) {
        AddCustomScentSheet(
            onDismiss = { showCustomSheet = false },
            weather = weather,
            cityName = cityName,
            onSave = { name, brand, format, accords, primarySeason ->
                viewModel.addCustomToWardrobe(name, brand, format, accords, primarySeason)
                showCustomSheet = false
            }
        )
    }
}
/** Utility bar: live-location pill (tap re-detects GPS / requests
 *  permission — never a preset dropdown) + glass add button (right). */
@Composable
internal fun UtilityBar(
    cityName: String,
    onLocationTap: () -> Unit,
    onAdd: () -> Unit,
    onInfo: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            onClick = onLocationTap,
            shape = RoundedCornerShape(50),
            color = scheme.surface.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, scheme.outlineVariant),
            shadowElevation = 2.dp,
            modifier = Modifier.height(32.dp)
        ) {
            Row(
                Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.LocationOn,
                    contentDescription = "Location — tap to refresh",
                    tint = scheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    cityName,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = scheme.onSurface,
                    maxLines = 1
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = "Refresh location",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(Modifier.weight(1f))
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(1.dp, Color(0xFFE6EAF2)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    IconButton(onClick = onInfo) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = "About FragWeather",
                            tint = Color(0xFF1F2937),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = scheme.surface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    IconButton(onClick = onAdd) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add custom scent",
                            tint = scheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

/** Figma labeled filter row: fixed 62dp uppercase label + scrolling chips. */
@Composable
private fun FilterRow(
    label: String,
    items: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label.uppercase(),
            Modifier.width(74.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(items, key = { it }) { item ->
                FwChip(label = item, active = item == selected, small = true) { onSelect(item) }
            }
        }
    }
}

/** Mood filters for the Home pill bar. Predicates read the bottle's top accord
 * terms (from the catalogue row or the custom declaration) plus today's score. */
internal enum class MoodFilter(val label: String) {
    ALL("All"),
    HOT_HUMID("Hot & Humid"),
    FRESH("Fresh"),
    WOODY("Woody"),
    ATTARS("Attars"),
    EVENING("Evening");

    fun matches(scored: ScoredWardrobeItem, weather: com.fragweather.app.data.Weather?): Boolean {
        // Defensive lowercase: catalogue terms arrive lowercase, but custom
        // bottles must match identically regardless of declaration casing.
        val terms = scored.accordTerms.map { it.lowercase() }
        fun anyTerm(vararg keys: String) = terms.any { t -> keys.any { k -> k in t } }
        return when (this) {
            ALL -> true
            HOT_HUMID -> weather != null && weather.apparentTemperatureC >= 25 &&
                (scored.score?.accordPhysics ?: 0) >= 60
            FRESH -> anyTerm("fresh", "aquatic", "citrus", "green", "fruity", "marine", "ozonic")
            WOODY -> anyTerm("woody", "oud", "cedar", "sandal", "vetiver")
            // Attars: the wardrobe format flag OR an attar/oil concentration
            // (covers bottles added before the format flag was set).
            ATTARS -> scored.item.wardrobeFormat == WardrobeFormat.ATTAR ||
                scored.item.concentration.lowercase().let { "attar" in it || "oil" in it }
            EVENING -> anyTerm("amber", "vanilla", "oud", "leather", "spicy", "tobacco", "coffee", "smoky")
        }
    }
}

@Composable
private fun MoodChip(mood: MoodFilter, selected: Boolean, onClick: () -> Unit) {
    FwChip(label = mood.label, active = selected, small = true, onClick = onClick)
}
@Composable
private fun OccasionChip(occasion: Occasion, selected: Boolean, onClick: () -> Unit) {
    FwChip(label = occasion.label, active = selected, small = true, onClick = onClick)
}
/** Shelf always opens at its first card (#2 overall) after a reset. */
internal const val SHELF_START_INDEX = 0

/**
 * Identity of the wardrobe shelf content: changes whenever the mood or
 * occasion filter, the top-ranked bottle, or the list size changes.
 * The shelf LaunchedEffect keys on this so scroll resets to #2 on any
 * re-filter/re-sort (unit-tested in WardrobeCarouselResetTest).
 */
internal fun shelfResetKey(moodLabel: String, occasionLabel: String, firstItemId: Long?, filteredSize: Int): String =
    "$moodLabel|$occasionLabel|${firstItemId ?: -1}|$filteredSize"

/** Flacon/wave brand mark drawn on Canvas: sprayer, neck, bottle outline, wave line. */
@Composable
internal fun CanvasMark(modifier: Modifier = Modifier.size(34.dp)) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // sprayer + neck
        drawRect(primary, Offset(w * 0.36f, h * 0.10f), androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.09f))
        drawRect(primary, Offset(w * 0.43f, h * 0.19f), androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.17f))
        // bottle body
        drawRoundRect(
            color = primary,
            topLeft = Offset(w * 0.27f, h * 0.36f),
            size = androidx.compose.ui.geometry.Size(w * 0.46f, h * 0.54f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
            style = Stroke(width = 2.5f)
        )
        // wave inside the flacon
        val wave = Path().apply {
            moveTo(w * 0.33f, h * 0.64f)
            cubicTo(w * 0.42f, h * 0.54f, w * 0.52f, h * 0.74f, w * 0.67f, h * 0.64f)
        }
        drawPath(wave, primary, style = Stroke(width = 2f))
    }
}

/** 40.dp circular header button on the curved header container. */
@Composable
private fun HeaderCircleButton(
    onClick: () -> Unit,
    description: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 0.dp,
        modifier = Modifier.size(40.dp)
    ) {
        IconButton(onClick = onClick) {
            Box(contentAlignment = Alignment.Center) {
                // contentDescription lives on the button semantics via the icon inside.
                content()
            }
        }
    }
}

internal fun greetingForHour(hour: Int): String = when {
    hour in 5..11 -> "Good morning"
    hour in 12..16 -> "Good afternoon"
    hour in 17..20 -> "Good evening"
    else -> "Good night" // 21..23 and 00..04
}

private fun greetingText(): String = greetingForHour(java.time.LocalTime.now().hour)


/** Figma hero: white elevated card, tone BEST MATCH pill, bottle remove
 * button, 30sp title, 3-column score summary, navy View Breakdown CTA.
 * (No "Built for..." line and no spray/dab advice, by design.) */
@Composable
private fun HeroBestMatchCard(
    scored: ScoredWardrobeItem,
    weather: com.fragweather.app.data.Weather?,
    onClick: () -> Unit,
    onWearFeedback: (Int) -> Unit = {}
) {
    val item = scored.item
    val isAttar = item.wardrobeFormat == WardrobeFormat.ATTAR
    val isCatalogue = item.perfumeId > 0 && item.customAccords.isBlank()
    val haptic = LocalHapticFeedback.current
    var showBreakdown by remember(item.id) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val score = scored.score
    val display = scored.displayTotal
    val tone = toneFor(display.coerceAtLeast(0))

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = isCatalogue) { onClick() }
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = tone.bg, contentColor = tone.fg) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(tone.fg)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "BEST MATCH · ${if (display < 0) "—" else display}%",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.88.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.background,
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    modifier = Modifier.size(44.dp)
                ) {
                    // Decorative only: tapping the bottle icon must never
                    // add/remove from the wardrobe. Removal lives on the
                    // explicit trash controls (Detail saved rows).
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (isAttar) {
                            Icon(
                                Icons.Rounded.WaterDrop,
                                contentDescription = "Attar / Oil bottle",
                                tint = scheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            CanvasMark(Modifier.size(22.dp))
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                item.name,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.9).sp
                ),
                maxLines = 2
            )
            val subtitle = listOfNotNull(
                item.brand.ifBlank { null },
                item.concentration.ifBlank { null },
                if (isAttar) "Attar / Oil" else "Spray"
            ).joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            if (showBreakdown && score != null) {
                Spacer(Modifier.height(12.dp))
                score.notes.forEach { note ->
                    Text(
                        "•  $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(2.dp))
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    if (isCatalogue) onClick() else showBreakdown = !showBreakdown
                },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                colors = jetCtaButtonColors(),
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    "View Breakdown",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(12.dp))
            WearFeedbackPills(onFeedback = onWearFeedback)
        }
    }
}


/** Figma wardrobe shelf card (148dp): rank + remove row, tone ring,
 * name, brand, concentration type badge. */
@Composable
private fun WardrobeSquareCard(
    scored: ScoredWardrobeItem,
    rank: Int,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val item = scored.item
    val isCatalogue = item.perfumeId > 0 && item.customAccords.isBlank()
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme

    Surface(
            shape = RoundedCornerShape(22.dp),
            color = scheme.surface.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier
                .width(148.dp)
                .clickable(enabled = isCatalogue) { onClick() }
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "#$rank",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = scheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRemove()
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove ${item.name} from wardrobe",
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                ScoreRingValue(
                    value = if (scored.displayTotal < 0) null else scored.displayTotal,
                    size = 48.dp,
                    strokeWidth = 4.dp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp
                    ),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    item.brand,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                TypeBadge(
                    if (item.perfumeId == 0L) "Custom" else item.concentration.ifBlank { "—" }
                )
            }
        }
}

/** Figma dashed trailing shelf card: "Add an unlisted attar or bottle". */
@Composable
private fun AddDashedCard(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dashColor = scheme.onSurface.copy(alpha = 0.16f)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surface.copy(alpha = 0.4f),
        modifier = Modifier
            .width(148.dp)
            .height(196.dp)
            .drawBehind {
                drawRoundRect(
                    color = dashColor,
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                    ),
                    cornerRadius = CornerRadius(22.dp.toPx())
                )
            }
            .clickable(onClick = onClick)
    ) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = scheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Add an unlisted\nattar or bottle",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 17.sp
                ),
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

private val CUSTOM_ACCORD_OPTIONS = listOf(
    "Citrus", "Woody", "Vanilla", "Amber", "Oud", "Musky",
    "Fresh Spicy", "Sweet", "Floral", "Fruity", "Patchouli", "Leather"
)

private val CUSTOM_SEASON_OPTIONS = listOf(
    "Summer" to "SUMMER",
    "Winter" to "WINTER",
    "Spring" to "SPRING",
    "Fall" to "FALL",
    "All-Season" to "ALL_SEASON"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddCustomScentSheet(
    onDismiss: () -> Unit,
    weather: com.fragweather.app.data.Weather?,
    cityName: String,
    onSave: (name: String, brand: String, format: WardrobeFormat, accords: List<String>, primarySeason: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var format by remember { mutableStateOf(WardrobeFormat.SPRAY) }
    var selectedAccords by remember { mutableStateOf<List<String>>(emptyList()) }
    var primarySeason by remember { mutableStateOf("ALL_SEASON") }
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme

    // Live tonight estimate from the real 40/35/25 engine on a synthetic
    // custom bottle (same path the saved bottle will be scored by).
    val previewScore = remember(selectedAccords, primarySeason, format, weather) {
        weather?.let { w ->
            ScoringEngine.scoreWardrobe(
                WardrobeItem(
                    id = 0L, perfumeId = 0L,
                    name = name.ifBlank { "Custom scent" },
                    brand = brand,
                    format = format.name,
                    concentration = if (format == WardrobeFormat.ATTAR) "Pure Oil" else "EDP",
                    customAccords = ScoringEngine.encodeCustomAccords(selectedAccords),
                    primarySeason = primarySeason,
                    addedAt = 0L
                ),
                null, w
            ).total
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        containerColor = scheme.surface,
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp)
                    .size(width = 40.dp, height = 5.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scheme.onSurface.copy(alpha = 0.15f))
            )
        }
    ) {
        Column(Modifier.fillMaxWidth().imePadding()) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Add custom scent",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.48).sp
                            )
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "For bottles and attars not in the catalogue—ranked right alongside your wardrobe.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            ),
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = scheme.onSurface.copy(alpha = 0.06f),
                        modifier = Modifier.size(32.dp)
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Close sheet",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.surface.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, scheme.outlineVariant)
                ) {
                    Column {
                        SheetField("Name", name, { name = it.take(60) }, "e.g. Royal Oud Musk")
                        HorizontalDivider(
                            Modifier.padding(horizontal = 16.dp),
                            color = scheme.outlineVariant
                        )
                        SheetField("Brand", brand, { brand = it.take(40) }, "e.g. Homemade, Arabian oud shop")
                    }
                }
                Spacer(Modifier.height(20.dp))

                FwEyebrow("Type")
                Spacer(Modifier.height(8.dp))
                FwSegmented(
                    options = listOf("Spray", "Attar / Oil"),
                    selectedIndex = if (format == WardrobeFormat.ATTAR) 1 else 0,
                    onSelect = { format = if (it == 1) WardrobeFormat.ATTAR else WardrobeFormat.SPRAY }
                )
                Spacer(Modifier.height(20.dp))

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FwEyebrow("Main accords", Modifier.weight(1f))
                    Text(
                        "${selectedAccords.size} selected",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = scheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CUSTOM_ACCORD_OPTIONS.forEach { accord ->
                        val selected = accord in selectedAccords
                        FwChip(label = accord, active = selected, small = true) {
                            selectedAccords = when {
                                selected -> selectedAccords - accord
                                selectedAccords.size < 3 -> selectedAccords + accord
                                else -> selectedAccords
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))

                FwEyebrow("Primary season")
                Spacer(Modifier.height(8.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CUSTOM_SEASON_OPTIONS.forEach { (label, code) ->
                        FwChip(label = label, active = primarySeason == code, small = true) {
                            primarySeason = code
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = scheme.onSurface.copy(alpha = 0.035f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ScoreRingValue(value = previewScore, size = 46.dp, strokeWidth = 3.5.dp)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                "Estimated for tonight",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = scheme.onSurface
                            )
                            Text(
                                if (weather != null) {
                                    "${weather.apparentTemperatureC.roundToInt()}° RealFeel · ${weather.humidityPercent}% humidity in $cityName"
                                } else {
                                    "Waiting for weather…"
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
            HorizontalDivider(color = scheme.outlineVariant)
            Box(
                Modifier
                    .padding(horizontal = 24.dp)
                    .padding(top = 12.dp)
                    .padding(bottom = 24.dp)
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSave(name.trim(), brand.trim(), format, selectedAccords, primarySeason)
                    },
                    enabled = name.isNotBlank() && selectedAccords.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = jetCtaButtonColors(),
                    shape = RoundedCornerShape(50)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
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
        }
    }
}

@Composable
private fun SheetField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp
            ),
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = scheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    inner()
                }
            }
        )
    }
}

/** Crisp inline Git diamond mark drawn with Canvas (no drawable asset needed). */
@Composable
private fun GitMark(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.size(28.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val pad = 3.dp.toPx()
        val top = Offset(cx, pad)
        val right = Offset(w - pad, cy)
        val bottom = Offset(cx, h - pad)
        val left = Offset(pad, cy)
        val center = Offset(cx, cy)
        val diamond = Path().apply {
            moveTo(top.x, top.y)
            lineTo(right.x, right.y)
            lineTo(bottom.x, bottom.y)
            lineTo(left.x, left.y)
            close()
        }
        drawPath(diamond, primary, style = Stroke(width = 1.8.dp.toPx()))
        drawLine(primary, top, center, strokeWidth = 1.4.dp.toPx())
        drawLine(primary, center, right, strokeWidth = 1.4.dp.toPx())
        drawLine(primary, center, bottom, strokeWidth = 1.4.dp.toPx())
        listOf(top, right, left).forEach { node ->
            drawCircle(primary, radius = 2.4.dp.toPx(), center = node)
        }
        drawCircle(primary, radius = 1.8.dp.toPx(), center = center)
    }
}

/** Opaque Fog/Jet/Ember About sheet (100% opaque content surface, not glass). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AboutSheet(onDismiss: () -> Unit, onResetWearFeedback: () -> Unit = {}) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0.0"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        AboutSheetContent(
            versionName = versionName,
            onDismiss = onDismiss,
            onResetWearFeedback = onResetWearFeedback
        )
    }
}

@Composable
internal fun AboutSheetContent(
    versionName: String,
    onDismiss: () -> Unit,
    onResetWearFeedback: () -> Unit = {}
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("About FragWeather", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "Weather-aware fragrance ranking for your sprays and attars — scored daily against RealFeel, humidity and wind.",
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant
        )
        Text(
            "Crafted by ${AboutInfo.CREATOR}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface
        )
        HorizontalDivider(thickness = 0.5.dp, color = scheme.onSurface.copy(alpha = 0.08f))

        Text(
            "Reach me",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            ),
            color = Color(0xFF64748B)
        )

        // GitHub row — Canvas Git mark; ACTION_VIEW in runCatching so a
        // missing browser can never crash the app.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AboutInfo.GITHUB_URL)))
                    }
                },
            shape = RoundedCornerShape(16.dp),
            color = if (isSystemInDarkTheme()) scheme.surfaceVariant else Color(0xFFF1F5F9)
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GitMark(Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("GitHub", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(AboutInfo.GITHUB_HANDLE, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open GitHub profile",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Email row — ACTION_SENDTO mailto; clipboard copy fallback when
        // no email client is installed.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val launched = runCatching {
                        context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(AboutInfo.MAILTO_URL)))
                    }.isSuccess
                    if (!launched) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("FragWeather email", AboutInfo.EMAIL))
                        Toast.makeText(context, "Email copied to clipboard", Toast.LENGTH_SHORT).show()
                    }
                },
            shape = RoundedCornerShape(16.dp),
            color = if (isSystemInDarkTheme()) scheme.surfaceVariant else Color(0xFFF1F5F9)
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Email,
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Email", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(AboutInfo.EMAIL, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open Email",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Instagram row — custom vector camera mark; clean profile URL.
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AboutInfo.INSTAGRAM_URL)))
                    }
                },
            shape = RoundedCornerShape(16.dp),
            color = if (isSystemInDarkTheme()) scheme.surfaceVariant else Color(0xFFF1F5F9)
        ) {
            Row(
                Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    InstagramIcon,
                    contentDescription = null,
                    tint = scheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Instagram", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(AboutInfo.INSTAGRAM_HANDLE, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open Instagram profile",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        TextButton(
            onClick = onResetWearFeedback,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reset wear feedback")
        }

        Text(
            AboutInfo.footer(versionName),
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant
        )
        TextButton(
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.textButtonColors(
                contentColor = scheme.onSurface
            )
        ) {
            Text("Close")
        }
    }
}

/** Crisp custom Instagram mark: rounded-square outline, lens circle, top-right dot. */
private val InstagramIcon: ImageVector = ImageVector.Builder(
    name = "Instagram",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f
).apply {
    val strokeBrush = SolidColor(Color.Black)
    path(fill = null, stroke = strokeBrush, strokeLineWidth = 1.8f) {
        moveTo(8f, 3f)
        horizontalLineTo(16f)
        arcTo(5f, 5f, 0f, false, true, 21f, 8f)
        verticalLineTo(16f)
        arcTo(5f, 5f, 0f, false, true, 16f, 21f)
        horizontalLineTo(8f)
        arcTo(5f, 5f, 0f, false, true, 3f, 16f)
        verticalLineTo(8f)
        arcTo(5f, 5f, 0f, false, true, 8f, 3f)
        close()
    }
    path(fill = null, stroke = strokeBrush, strokeLineWidth = 1.8f) {
        moveTo(12f, 8.5f)
        arcTo(3.5f, 3.5f, 0f, false, true, 12f, 15.5f)
        arcTo(3.5f, 3.5f, 0f, false, true, 12f, 8.5f)
        close()
    }
    path(fill = SolidColor(Color.Black)) {
        moveTo(17.6f, 5.7f)
        arcTo(0.7f, 0.7f, 0f, false, true, 17.6f, 7.1f)
        arcTo(0.7f, 0.7f, 0f, false, true, 17.6f, 5.7f)
        close()
    }
}.build()

/** Compact "How did it wear?" thumbs row (Home Best Match + Layering Lab). */
@Composable
internal fun WearFeedbackPills(onFeedback: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "How did it wear?",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = RoundedCornerShape(50),
            color = scheme.surfaceVariant,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier.clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onFeedback(1)
            }
        ) {
            Text(
                "👍 Worked",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(50),
            color = scheme.surfaceVariant,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier.clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onFeedback(-1)
            }
        ) {
            Text(
                "👎 Too heavy",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}
