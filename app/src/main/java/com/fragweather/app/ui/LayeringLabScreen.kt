package com.fragweather.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.WardrobeItem
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.LayerSlot
import com.fragweather.app.scoring.filterLayeringWardrobe
import com.fragweather.app.scoring.LayeringEngine
import com.fragweather.app.scoring.LayeringLabUiState
import com.fragweather.app.scoring.LayeringResult
import com.fragweather.app.scoring.LayeringScent
import com.fragweather.app.scoring.WearFeedbackBias
import com.fragweather.app.scoring.WearFeedbackKeys
import kotlin.math.roundToInt



/**
 * 100% Offline Layering Lab: pick a base bottle (worn first) and a topper,
 * and the deterministic [LayeringEngine] instantly scores compatibility,
 * today's-air fit, application order, expected profile, and blended accords
 * — all from the on-device catalogue and weather telemetry, no network.
 * Wardrobe bottles resolve first; the full offline catalogue is searchable.
 */
@Composable
fun LayeringLabScreen(
    viewModel: FragWeatherViewModel,
    weather: Weather?,
    initialBase: LayeringScent? = null,
    initialTop: LayeringScent? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var uiState by remember { mutableStateOf(LayeringLabUiState(base = initialBase, top = initialTop)) }

    // The picker query lives in the Lab state; mirror it into the shared
    // ViewModel search (debounced) so catalogue results follow the box.
    // Selecting/switching/clearing in the state resets the query, which
    // this effect propagates as an empty search.
    LaunchedEffect(uiState.query) { viewModel.onQueryChange(uiState.query) }

    // Leaving the Lab (back press / exit) resets scents + query so the next
    // entry from Wardrobe starts fresh. A base prefilled from Detail
    // ("Layer with this bottle") survives entry — this only runs on dispose.
    DisposableEffect(Unit) {
        onDispose {
            uiState = uiState.resetOnExit()
            viewModel.onQueryChange("")
        }
    }

    val query by viewModel.query.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val wardrobe by viewModel.wardrobe.collectAsStateWithLifecycle()
    val calibration by viewModel.communityCalibration.collectAsStateWithLifecycle()
    val feedback by viewModel.wearFeedback.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    val result = remember(uiState.base, uiState.top, weather, calibration, feedback) {
        val b = uiState.base
        val t = uiState.top
        if (b != null && t != null) {
            LayeringEngine.analyze(
                b, t, weather,
                community = calibration,
                personalBias = WearFeedbackBias.pairBias(
                    feedback, b.perfume, t.perfume,
                    weather?.apparentTemperatureC ?: 24.0,
                    weather?.humidityPercent ?: 65
                )
            )
        } else {
            null
        }
    }

    fun apply(slot: LayerSlot, scent: LayeringScent) {
        uiState = uiState.select(slot, scent)
    }

    fun pickWardrobe(item: WardrobeItem) {
        val slot = uiState.choosing ?: return
        if (item.perfumeId > 0 && item.customAccords.isBlank()) {
            viewModel.findPerfume(item.perfumeId) { found ->
                apply(slot, LayeringScent(found ?: syntheticPerfume(item), item.wardrobeFormat, item.concentration))
            }
        } else {
            apply(slot, LayeringScent(syntheticPerfume(item), item.wardrobeFormat, item.concentration))
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 40.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outlineVariant),
                shadowElevation = 1.dp,
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Layering Lab",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (weather != null) {
                        "${weather.apparentTemperatureC.roundToInt()}° RealFeel · ${weather.humidityPercent}% humidity"
                    } else {
                        "Blend two bottles — weather loading…"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = scheme.onSurfaceVariant
                )
            }
            TypeBadge("100% Offline")
        }

        Spacer(Modifier.height(20.dp))

        LayerSlotCard(
            eyebrow = "Base · applied first",
            emptyTitle = "Choose a base scent",
            helper = "Heavier, longer-lasting bottle — or an attar/oil.",
            scent = uiState.base,
            communityBadge = uiState.base?.let { calibration?.badgeFor(it.perfume) },
            onChoose = { uiState = uiState.openPicker(LayerSlot.BASE) },
            onClear = { uiState = uiState.clear(LayerSlot.BASE) }
        )

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Surface(
                shape = CircleShape,
                color = scheme.surface,
                border = BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier
                    .size(40.dp)
                    .clickable { uiState = uiState.swap() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Rounded.SwapVert,
                        contentDescription = "Swap base and topper",
                        tint = scheme.primary
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        LayerSlotCard(
            eyebrow = "Topper · layered on top",
            emptyTitle = "Choose a topper scent",
            helper = "Brighter, lighter bottle layered over the base.",
            scent = uiState.top,
            communityBadge = uiState.top?.let { calibration?.badgeFor(it.perfume) },
            onChoose = { uiState = uiState.openPicker(LayerSlot.TOP) },
            onClear = { uiState = uiState.clear(LayerSlot.TOP) }
        )

        if (uiState.choosing != null) {
            Spacer(Modifier.height(16.dp))
            OpaqueCard(shape = RoundedCornerShape(28.dp)) {
                Text(
                    if (uiState.choosing == LayerSlot.BASE) "Choose base scent" else "Choose topper scent",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Your wardrobe first, then the 140,228-fragrance offline catalogue.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = { uiState = uiState.withQuery(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search the offline catalogue") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (uiState.query.isNotEmpty()) {
                            IconButton(onClick = { uiState = uiState.clearQuery() }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(50)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Your wardrobe",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(8.dp))
                val pickerWardrobe = remember(wardrobe, uiState.query, uiState.choosing, uiState.base, uiState.top) {
                    val opposite = if (uiState.choosing == LayerSlot.BASE) uiState.top else uiState.base
                    filterLayeringWardrobe(wardrobe, uiState.query, opposite)
                }
                if (wardrobe.isEmpty()) {
                    Text(
                        "No saved bottles yet — search the catalogue below.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = scheme.onSurfaceVariant
                    )
                } else if (pickerWardrobe.isEmpty()) {
                    Text(
                        "No wardrobe bottles match \"${uiState.query}\".",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = scheme.onSurfaceVariant
                    )
                } else {
                    pickerWardrobe.forEach { item ->
                        PickerRow(
                            name = item.name,
                            sub = item.brand.ifBlank { "Custom scent" },
                            badge = if (item.perfumeId == 0L) "Custom" else formatLabel(item.wardrobeFormat),
                            onClick = { pickWardrobe(item) }
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Offline catalogue",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(8.dp))
                searchResults.take(10).forEach { perfume ->
                    val scent = LayeringScent.fromPerfume(perfume)
                    PickerRow(
                        name = perfume.name,
                        sub = perfume.brand,
                        badge = formatLabel(scent.format),
                        onClick = { apply(uiState.choosing!!, scent) }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                TextButton(onClick = { uiState = uiState.closePicker() }) {
                    Text("Done")
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (result != null) {
            LayeringResultCard(
                result = result,
                onWearFeedback = { rating ->
                    val b = uiState.base
                    val t = uiState.top
                    if (b != null && t != null) {
                        viewModel.recordWearFeedback(
                            WearFeedbackKeys.bottleKey(b.perfume),
                            WearFeedbackKeys.bottleKey(t.perfume),
                            rating
                        )
                    }
                }
            )
        } else {
            OpaqueCard(shape = RoundedCornerShape(28.dp)) {
                Text(
                    "Pick a base and a topper to calculate instantly.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = scheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Oil first on pulse points, spray topper on clothing — or spray over spray, base first.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LayerSlotCard(
    eyebrow: String,
    emptyTitle: String,
    helper: String,
    scent: LayeringScent?,
    communityBadge: String? = null,
    onChoose: () -> Unit,
    onClear: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    OpaqueCard(shape = RoundedCornerShape(28.dp)) {
        Text(
            eyebrow.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            ),
            color = scheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        Text(
            scent?.perfume?.name ?: emptyTitle,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            scent?.perfume?.brand?.ifBlank { "Custom scent" } ?: helper,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (scent != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeBadge(formatLabel(scent.format))
                Spacer(Modifier.width(6.dp))
                TypeBadge(scent.concentration.ifBlank { "—" })
                communityBadge?.let { badge ->
                    Spacer(Modifier.width(6.dp))
                    TypeBadge(badge)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row {
            Button(
                onClick = onChoose,
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(50),
                colors = jetCtaButtonColors()
            ) {
                Text(
                    if (scent == null) "Choose scent" else "Change scent",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
            if (scent != null) {
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Clear")
                }
            }
        }
    }
}

@Composable
private fun PickerRow(name: String, sub: String, badge: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clickable { onClick() }
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    sub,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            TypeBadge(badge)
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun LayeringResultCard(result: LayeringResult, onWearFeedback: (Int) -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    OpaqueCard(shape = RoundedCornerShape(28.dp)) {
        Text(
            "Compatibility",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScoreRingValue(value = result.compatibilityScore, size = 104.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    result.verdictLabel,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Today's Air Fit ${result.weatherFitScore}%" +
                        (result.weatherDescription?.let { " · $it" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = scheme.onSurfaceVariant
                )
                result.weatherNote?.let { note ->
                    Spacer(Modifier.height(2.dp))
                    Text(
                        note,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = scheme.primary
                    )
                }
            }
        }

        result.communityBadge?.let { badge ->
            Spacer(Modifier.height(10.dp))
            TypeBadge(badge)
        }
        result.communityInsight?.let { insight ->
            Spacer(Modifier.height(8.dp))
            Text(
                insight,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = scheme.onSurfaceVariant
            )
        }

        if (result.warnings.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            result.warnings.forEach { warning ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = scheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        warning,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = scheme.error,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = scheme.outlineVariant)
        Spacer(Modifier.height(16.dp))

        Text(
            "Application order",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        Spacer(Modifier.height(4.dp))
        Text(
            result.suggestedApplication,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
        )

        Spacer(Modifier.height(16.dp))
        Text(
            "Expected scent profile",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        Spacer(Modifier.height(6.dp))
        result.expectedProfile.forEach { bullet ->
            Text(
                "• $bullet",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp)
            )
            Spacer(Modifier.height(6.dp))
        }

        Spacer(Modifier.height(12.dp))
        WearFeedbackPills(onFeedback = onWearFeedback)
        Spacer(Modifier.height(16.dp))
        Text(
            "Blended accords",
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
        Spacer(Modifier.height(10.dp))
        if (result.combinedAccords.isEmpty()) {
            Text(
                "No accords listed for this pair.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                color = scheme.onSurfaceVariant
            )
        } else {
            result.combinedAccords.forEach { accord ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        accord.name.replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${accord.score}%",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(scheme.onSurface.copy(alpha = 0.12f))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((accord.score / 100f).coerceIn(0f, 1f))
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scheme.primary)
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

private fun formatLabel(format: WardrobeFormat): String =
    if (format == WardrobeFormat.ATTAR) "Attar / Oil" else "Spray"

private fun syntheticPerfume(item: WardrobeItem): Perfume = Perfume(
    id = item.perfumeId,
    name = item.name,
    brand = item.brand,
    accordsRaw = item.customAccords
)
