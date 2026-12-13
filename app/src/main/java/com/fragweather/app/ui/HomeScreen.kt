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
    onWardrobeItemClick: (WardrobeItem) -> Unit,
    onRemoveWardrobeItem: (WardrobeItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val rankedWardrobe = viewModel.rankedWardrobe.collectAsStateWithLifecycle().value
    val todayPicks = viewModel.todayPicks.collectAsStateWithLifecycle().value
    val today = LocalDate.now()
    val season = ScoringEngine.seasonFor(today)
    val dateText = today.format(DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.getDefault()))
    var showCustomSheet by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }

    var mood by remember { mutableStateOf(MoodFilter.ALL) }
    val occasion = viewModel.selectedOccasion.collectAsStateWithLifecycle().value
    val filteredWardrobe = rankedWardrobe.filter { mood.matches(it, weather) }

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
        // Layer 1: curved top header — flacon mark + title/subtitle, circular location/info buttons.
        Surface(
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            color = if (isSystemInDarkTheme()) Color(0xFF191E2C) else Color(0xFFDCE3F5),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CanvasMark()
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "FragWeather",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        if (locationFallback) "Dhaka · ${season.label}" else "Your location · ${season.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                HeaderCircleButton(onClick = onUseMyLocation, description = "Use my location") {
                    if (weatherLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Outlined.LocationOn, contentDescription = "Use my location")
                    }
                }
                Spacer(Modifier.width(8.dp))
                HeaderCircleButton(onClick = { showAboutSheet = true }, description = "About FragWeather") {
                    Icon(Icons.Outlined.Info, contentDescription = "About FragWeather")
                }
            }
        }
        Spacer(Modifier.height(16.dp))

        // Layer 2: horizontal mood pill bar — filters/highlights the wardrobe shelf below.
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(MoodFilter.entries) { m ->
                MoodChip(m, selected = mood == m) { mood = m }
            }
        }
        Spacer(Modifier.height(10.dp))

        // Layer 2b: occasion pill bar — blends 70% weather + 30% occasion fit
        // into the displayed scores and re-ranks the wardrobe (ALL = unchanged).
        LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(Occasion.entries) { o ->
                OccasionChip(o, selected = occasion == o) { viewModel.setOccasion(o) }
            }
        }
        Spacer(Modifier.height(20.dp))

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

            // Layer 3: editorial greeting + tracked place/weather sub-line.
            Column {
                Text(
                    greetingText(),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 28.sp, lineHeight = 33.sp),
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                val city = if (locationFallback) "Dhaka" else "Your location"
                val tempLabel = weather?.temperatureC?.roundToInt()?.let { "$it°" } ?: "—"
                Text(
                    "${today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)).uppercase(Locale.US)} · ${city.uppercase(Locale.US)} $tempLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                if (weather == null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            if (locationFallback) "Using Dhaka fallback coordinates" else "Using device coordinates",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Layers 3+4: pastel hero #1, then the horizontal wardrobe shelf.
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Your Wardrobe",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(36.dp)
                    ) {
                        IconButton(onClick = { showCustomSheet = true }) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Add custom scent",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))

                when {
                    rankedWardrobe.isEmpty() -> OpaqueCard {
                        Column {
                            Text("No bottles yet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Search the catalogue or add a custom scent — sprays and attars/oils are ranked here against today’s RealFeel and humidity.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = onGoToSearch,
                                    modifier = Modifier.weight(1f),
                                    colors = jetCtaButtonColors()
                                ) {
                                    Text("Search catalogue")
                                }
                                OutlinedButton(
                                    onClick = { showCustomSheet = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add custom scent")
                                }
                            }
                        }
                    }
                    filteredWardrobe.isEmpty() -> Text(
                        "No scents match ${mood.label} today.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> {
                        val hero = filteredWardrobe.first()
                        HeroBestMatchCard(
                            scored = hero,
                            weather = weather,
                            onClick = { onWardrobeItemClick(hero.item) },
                            onRemove = { onRemoveWardrobeItem(hero.item) }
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
                        }
                    }
                }
            }

            // Layer 5: compact best catalogue matches.
            Column {
                SectionTitle("Best catalogue matches today", trailing = if (catalogueReady) "${String.format(Locale.US, "%,d", catalogueCount)} fragrances" else null)
                if (!catalogueReady) {
                    Text("Catalogue loading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (todayPicks.isEmpty()) {
                    Text("Scoring fragrances for today’s weather…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        todayPicks.take(5).forEach { scored ->
                            PerfumeRowCard(scored.perfume, scored.score.total, onClick = { onPerfumeClick(scored.perfume) })
                        }
                    }
                    TextButton(onClick = onGoToSearch) {
                        Text("Search the full catalogue")
                    }
                }
            }
            Spacer(Modifier.height(52.dp))
        }
    }

    if (showAboutSheet) {
        AboutSheet(onDismiss = { showAboutSheet = false })
    }

    if (showCustomSheet) {
        AddCustomScentSheet(
            onDismiss = { showCustomSheet = false },
            onSave = { name, brand, format, accords, primarySeason ->
                viewModel.addCustomToWardrobe(name, brand, format, accords, primarySeason)
                showCustomSheet = false
            }
        )
    }
}
/** Mood filters for the Home pill bar. Predicates read the bottle's top accord
 * terms (from the catalogue row or the custom declaration) plus today's score. */
private enum class MoodFilter(val label: String) {
    ALL("All"),
    HOT_HUMID("Hot & Humid"),
    FRESH("Fresh"),
    WOODY("Woody"),
    ATTARS("Attars"),
    EVENING("Evening");

    fun matches(scored: ScoredWardrobeItem, weather: com.fragweather.app.data.Weather?): Boolean {
        val terms = scored.accordTerms
        fun anyTerm(vararg keys: String) = terms.any { t -> keys.any { k -> k in t } }
        return when (this) {
            ALL -> true
            HOT_HUMID -> weather != null && weather.apparentTemperatureC >= 25 &&
                (scored.score?.accordPhysics ?: 0) >= 60
            FRESH -> anyTerm("fresh", "aquatic", "citrus", "green", "fruity")
            WOODY -> anyTerm("woody", "oud", "cedar", "sandal", "vetiver")
            ATTARS -> scored.item.wardrobeFormat == WardrobeFormat.ATTAR
            EVENING -> anyTerm("amber", "vanilla", "oud", "leather", "spicy", "tobacco", "coffee", "smoky")
        }
    }
}

@Composable
private fun MoodChip(mood: MoodFilter, selected: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) Color(0xFFDCE3F5) else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) Color(0xFF3B5284) else MaterialTheme.colorScheme.onSurfaceVariant,
        shadowElevation = 0.dp,
        modifier = Modifier.clickable {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    ) {
        Text(
            mood.label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Occasion pill — same Mist & Slate styling as [MoodChip]. */
@Composable
private fun OccasionChip(occasion: Occasion, selected: Boolean, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) Color(0xFFDCE3F5) else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) Color(0xFF3B5284) else MaterialTheme.colorScheme.onSurfaceVariant,
        shadowElevation = 0.dp,
        modifier = Modifier.clickable {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
    ) {
        Text(
            occasion.label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1
        )
    }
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
private fun CanvasMark() {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(34.dp)) {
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

private fun greetingText(): String {
    val hour = java.time.LocalTime.now().hour
    return when {
        hour < 12 -> "Good morning"
        hour < 18 -> "Good afternoon"
        else -> "Good evening"
    }
}

/** One-line wear verdict for the hero card: built for today's RealFeel + humidity. */
private fun verdictText(score: com.fragweather.app.scoring.ScoreBreakdown, weather: com.fragweather.app.data.Weather?): String {
    val temp = weather?.apparentTemperatureC?.roundToInt()
    val humidity = weather?.humidityPercent
    return if (temp != null && humidity != null) {
        "Built for $temp° RealFeel & $humidity% humidity"
    } else {
        "Built for today's weather"
    }
}

/** Pastel gradient hero card for the #1 (top filtered) wardrobe bottle. */
@Composable
private fun HeroBestMatchCard(
    scored: ScoredWardrobeItem,
    weather: com.fragweather.app.data.Weather?,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val item = scored.item
    val isAttar = item.wardrobeFormat == WardrobeFormat.ATTAR
    val isCatalogue = item.perfumeId > 0 && item.customAccords.isBlank()
    val customTerms = ScoringEngine.customAccordTerms(item)
    val haptic = LocalHapticFeedback.current
    var showBreakdown by remember(item.id) { mutableStateOf(false) }
    val ink = Color(0xFF14171F)
    val muted = Color(0xFF5A6275)
    val brush = Brush.linearGradient(
        listOf(Color(0xFFC8D4F0), Color(0xFFEDE4F2), Color(0xFFDCE4F7))
    )

    Column(
        Modifier
            .fillMaxWidth()
            .background(brush, RoundedCornerShape(24.dp))
            .clickable(enabled = isCatalogue) { onClick() }
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.55f)) {
                Text(
                    "✦ BEST MATCH · ${if (scored.displayTotal < 0) "—" else scored.displayTotal}%",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 1
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRemove()
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${item.name} from wardrobe",
                    tint = ink.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp, lineHeight = 28.sp),
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 2
        )
        val subtitle = listOfNotNull(
            item.brand.ifBlank { null },
            item.concentration.ifBlank { null },
            if (isAttar) "Attar / Oil" else "Spray"
        ).joinToString(" · ")
        if (subtitle.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1)
        }
        if (customTerms.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                customTerms.take(3).forEach { term ->
                    NoteChip(term.name.replaceFirstChar { it.uppercase() })
                }
            }
        }
        scored.score?.let { score ->
            Spacer(Modifier.height(8.dp))
            Text(
                verdictText(score, weather),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            if (showBreakdown) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Season ${score.season.label} ${score.seasonal} · Accord physics ${score.accordPhysics} · Humidity/wind ${score.projection}",
                    style = MaterialTheme.typography.bodySmall,
                    color = muted,
                    maxLines = 2
                )
            }
            scored.occasionTip?.let { tip ->
                Spacer(Modifier.height(4.dp))
                Text(
                    tip,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ink,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                if (isCatalogue) onClick() else showBreakdown = !showBreakdown
            },
            colors = jetCtaButtonColors(),
            shape = RoundedCornerShape(50)
        ) {
            Text(if (isCatalogue) "View Notes" else "View Breakdown", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** 148.dp square wardrobe shelf card with gradient tile and circular % badge. */
@Composable
private fun WardrobeSquareCard(
    scored: ScoredWardrobeItem,
    rank: Int,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val item = scored.item
    val isAttar = item.wardrobeFormat == WardrobeFormat.ATTAR
    val isCatalogue = item.perfumeId > 0 && item.customAccords.isBlank()
    val haptic = LocalHapticFeedback.current
    val ink = Color(0xFF14171F)
    val container = if (isSystemInDarkTheme()) Color(0xFF1D2333) else Color(0xFFE4E9F5)
    val tileBrush = if (isAttar) {
        Brush.linearGradient(listOf(Color(0xFFB59BC4), Color(0xFFD5C3E0)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF8FA2C9), Color(0xFFB8C5E2)))
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = container,
        shadowElevation = 0.dp,
        modifier = Modifier
            .width(148.dp)
            .clickable(enabled = isCatalogue) { onClick() }
    ) {
        Column(Modifier.padding(14.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(tileBrush)
            ) {
                Text(
                    "#$rank",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = ink.copy(alpha = 0.75f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )
                Icon(
                    if (isAttar) Icons.Rounded.WaterDrop else Icons.Rounded.Science,
                    contentDescription = if (isAttar) "Attar / Oil" else "Spray",
                    tint = ink.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(18.dp)
                )
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(52.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.88f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${if (scored.displayTotal < 0) "—" else scored.displayTotal}%",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ink,
                        maxLines = 1
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                item.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    listOfNotNull(item.brand.ifBlank { null }, item.concentration.ifBlank { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRemove()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove ${item.name} from wardrobe",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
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
private fun AddCustomScentSheet(
    onDismiss: () -> Unit,
    onSave: (name: String, brand: String, format: WardrobeFormat, accords: List<String>, primarySeason: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var format by remember { mutableStateOf(WardrobeFormat.SPRAY) }
    var selectedAccords by remember { mutableStateOf<List<String>>(emptyList()) }
    var primarySeason by remember { mutableStateOf("ALL_SEASON") }
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Add custom scent", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "For bottles and attars not in the Fragrantica catalogue. It ranks on Home like any other bottle.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text("Name *") },
                placeholder = { Text("e.g. Royal Oud Musk") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = brand,
                onValueChange = { brand = it.take(40) },
                label = { Text("Brand (optional)") },
                placeholder = { Text("e.g. Homemade, Arabian oud shop") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WardrobeFormat.values().forEach { option ->
                    val selected = format == option
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                if (selected) 2.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { format = option },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(option.label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text(option.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            Text("Main accords (pick 2–3)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CUSTOM_ACCORD_OPTIONS.chunked(3).forEach { rowOptions ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowOptions.forEach { accord ->
                            val selected = accord in selectedAccords
                            Surface(
                                modifier = Modifier.clickable {
                                    selectedAccords = when {
                                        selected -> selectedAccords - accord
                                        selectedAccords.size < 3 -> selectedAccords + accord
                                        else -> selectedAccords
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Text(
                                    accord,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
            Text(
                when {
                    selectedAccords.isEmpty() -> "Pick at least one main accord."
                    selectedAccords.size == 1 -> "Pick one more accord for a sharper match."
                    else -> "${selectedAccords.size} selected: ${selectedAccords.joinToString(", ")}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text("Primary season", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CUSTOM_SEASON_OPTIONS.chunked(3).forEach { rowOptions ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowOptions.forEach { (label, code) ->
                            val selected = primarySeason == code
                            Surface(
                                modifier = Modifier.clickable { primarySeason = code },
                                shape = RoundedCornerShape(50),
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            ) {
                                Text(
                                    label,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSave(name.trim(), brand.trim(), format, selectedAccords, primarySeason)
                },
                enabled = name.isNotBlank() && selectedAccords.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                colors = jetCtaButtonColors()
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Save to wardrobe")
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Cancel")
            }
        }
    }
}

private const val GITHUB_URL = "https://github.com/codeblocker28"
private const val EMAIL_ADDRESS = "codeblocker28@gmail.com"
private const val MAILTO_URL = "mailto:codeblocker28@gmail.com"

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
private fun AboutSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = scheme.surface
    ) {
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
                "made by SOMEONE YOU MAY KNOW",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface
            )
            HorizontalDivider(thickness = 0.5.dp, color = scheme.onSurface.copy(alpha = 0.08f))

            // GitHub row — Canvas Git mark; ACTION_VIEW in runCatching so a
            // missing browser can never crash the app.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)))
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                color = scheme.surfaceVariant
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GitMark()
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("GitHub", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("@codeblocker28", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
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
                            context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse(MAILTO_URL)))
                        }.isSuccess
                        if (!launched) {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("FragWeather email", EMAIL_ADDRESS))
                            Toast.makeText(context, "Email copied to clipboard", Toast.LENGTH_SHORT).show()
                        }
                    },
                shape = RoundedCornerShape(16.dp),
                color = scheme.surfaceVariant
            ) {
                Row(
                    Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Email,
                            contentDescription = null,
                            tint = scheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Email", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(EMAIL_ADDRESS, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
            }

            Text(
                "FragWeather 1.0 · 140,228 fragrances · Open-Meteo weather",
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
}
