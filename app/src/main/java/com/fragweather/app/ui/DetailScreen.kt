package com.fragweather.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.WardrobeFormat
import com.fragweather.app.data.Weather
import com.fragweather.app.scoring.ScoringEngine
import kotlin.math.roundToInt

@Composable
fun DetailScreen(
    perfume: Perfume,
    weather: Weather?,
    viewModel: FragWeatherViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val score = remember(perfume.id, weather) { weather?.let { ScoringEngine.score(perfume, it) } }
    val occasion = viewModel.selectedOccasion.collectAsStateWithLifecycle().value
    val wardrobe by viewModel.wardrobe.collectAsStateWithLifecycle()
    val inWardrobe = wardrobe.filter { it.perfumeId == perfume.id }
    var format by remember(perfume.id) { mutableStateOf(WardrobeFormat.SPRAY) }
    var concentration by remember(perfume.id, format) {
        mutableStateOf(if (format == WardrobeFormat.ATTAR) "Pure Oil" else "EDP")
    }
    val occasionFit = remember(perfume.id, format, occasion, weather) {
        weather?.let { viewModel.occasionFitFor(perfume, format == WardrobeFormat.ATTAR) }
    }
    val haptic = LocalHapticFeedback.current

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 64.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header (opaque)
            OpaqueCard {
                Column {
                    Text(perfume.brand.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(perfume.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            Text(if (perfume.ratingAvg > 0f) "%.2f".format(perfume.ratingAvg) else "—", fontWeight = FontWeight.Bold)
                        }
                        Text("${"%,d".format(perfume.voteCount)} votes", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        perfume.year?.let { Text(it.toString(), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (perfume.gender.isNotBlank()) {
                            Text(perfume.gender.replaceFirstChar { c -> c.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (perfume.perfumers.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text("Perfumer: ${perfume.perfumers}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val stats = mutableListOf<String>()
                    if (perfume.longevityAvg > 0f) stats.add("Longevity ${perfume.longevityAvg.round1()}/5")
                    if (perfume.sillageAvg > 0f) stats.add("Sillage ${perfume.sillageAvg.round1()}/5")
                    if (perfume.priceValueAvg > 0f) stats.add("Value ${perfume.priceValueAvg.round1()}/5")
                    if (stats.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            stats.forEach { NoteChip(it) }
                        }
                    }
                }
            }

            // Suitability ring + breakdown (opaque)
            OpaqueCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ScoreRing(score, size = 132.dp, strokeWidth = 8.dp)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Today’s suitability", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        if (weather == null) {
                            Text("Waiting for weather…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Text(
                                "${weather.apparentTemperatureC.roundToInt()}°C RealFeel · ${weather.humidityPercent}% humidity · ${weather.windSpeedKmh.roundToInt()} km/h wind",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            if (score != null) {
                                BreakdownBar("Seasonal votes (40%)", score.seasonal)
                                Spacer(Modifier.height(6.dp))
                                BreakdownBar("Accord physics (35%)", score.accordPhysics)
                                Spacer(Modifier.height(6.dp))
                                BreakdownBar("Humidity / wind (25%)", score.projection)
                            }
                            occasionFit?.let { fit ->
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ) {
                                    Text(
                                        "${occasion.label} fit · ${fit.fit}%",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    fit.tip,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
                if (score != null) {
                    Spacer(Modifier.height(12.dp))
                    score.notes.forEach { note ->
                        Text("•  $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                    }
                }
            }

            // Add to wardrobe (spray vs attar/oil)
            OpaqueCard {
                SectionTitle("Add to my wardrobe")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    formatOptions().forEach { option ->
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
                Spacer(Modifier.height(10.dp))
                Text("Concentration", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    concentrationsFor(format).forEach { option ->
                        val selected = concentration == option
                        Surface(
                            modifier = Modifier.clickable { concentration = option },
                            shape = RoundedCornerShape(50),
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                option,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                if (inWardrobe.isEmpty()) {
                    Button(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.addToWardrobe(perfume, format.name, concentration)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = jetCtaButtonColors()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Add ${format.label.lowercase()} to wardrobe")
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        inWardrobe.forEach { item ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
                                    Text(
                                        "${if (item.wardrobeFormat == WardrobeFormat.ATTAR) "Attar / Oil" else "Spray"} · ${item.concentration}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        viewModel.removeFromWardrobe(item)
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from wardrobe")
                                }
                            }
                        }
                    }
                }
            }

            // Main accords
            OpaqueCard {
                SectionTitle("Main accords")
                if (perfume.accords.isEmpty()) {
                    Text("No accords listed for this fragrance.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    perfume.accords.take(8).forEach { term ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(term.name.replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(term.score.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { (term.score / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                            color = MaterialTheme.colorScheme.onSurface,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            drawStopIndicator = {},
                            gapSize = 0.dp
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }

            // Notes pyramid
            OpaqueCard {
                SectionTitle("Notes")
                NotesBlock("Top", perfume.notesTop)
                Spacer(Modifier.height(18.dp))
                NotesBlock("Middle", perfume.notesMiddle)
                Spacer(Modifier.height(18.dp))
                NotesBlock("Base", perfume.notesBase)
                if (perfume.notesFlatRaw.isNotBlank() && perfume.notesTop.isEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    NotesBlock("Flat", perfume.notesFlat)
                }
            }

            // Seasonal votes
            OpaqueCard {
                SectionTitle("Community seasons")
                SeasonBars(perfume)
            }

            if (perfume.description.isNotBlank()) {
                OpaqueCard {
                    SectionTitle("About")
                    Text(perfume.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Floating glass back button
        GlassSurface(
            Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .size(48.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
        }
    }
}

private fun formatOptions() = listOf(WardrobeFormat.SPRAY, WardrobeFormat.ATTAR)

private fun concentrationsFor(format: WardrobeFormat): List<String> =
    if (format == WardrobeFormat.ATTAR) listOf("Pure Oil", "Attar", "Musk Oil")
    else listOf("EDP", "EDT", "Parfum", "Body Mist")

@Composable
private fun BreakdownBar(label: String, value: Int) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$value", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(3.dp))
        LinearProgressIndicator(
            progress = { (value / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
            color = MaterialTheme.colorScheme.onSurface,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
            gapSize = 0.dp
        )
    }
}

@Composable
private fun NotesBlock(title: String, terms: List<com.fragweather.app.data.WeightedTerm>) {
    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    if (terms.isEmpty()) {
        Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        FlowChips(terms.take(12).map { term ->
            if (term.score > 0) "${term.name} · ${term.score}" else term.name
        })
    }
}

@Composable
private fun SeasonBars(perfume: Perfume) {
    val values = listOf(
        "Winter" to perfume.winter,
        "Spring" to perfume.spring,
        "Summer" to perfume.summer,
        "Autumn" to perfume.autumn
    )
    val max = (values.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    val currentSeason = ScoringEngine.seasonFor()
    values.forEach { (label, votes) ->
        val isCurrent = label == currentSeason.label
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                label + if (isCurrent) " *" else "",
                Modifier.width(84.dp),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal
            )
            LinearProgressIndicator(
                progress = { votes.toFloat() / max },
                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50)),
                color = MaterialTheme.colorScheme.onSurface,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
                gapSize = 0.dp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "%,d".format(votes),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))
    }
    if (perfume.people > 0) {
        Text(
            "${"%,d".format(perfume.people)} people voted · ${"%,d".format(perfume.day)} day / ${"%,d".format(perfume.night)} night",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
