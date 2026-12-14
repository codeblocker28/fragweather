package com.fragweather.app.ui

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fragweather.app.data.Perfume
import com.fragweather.app.scoring.LayeringScent
import com.fragweather.app.location.LocationProvider
import kotlin.math.roundToInt

private enum class Tab { HOME, SEARCH, WARDROBE }

@Composable
fun FragWeatherApp(viewModel: FragWeatherViewModel) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(Tab.HOME) }
    var detailPerfume by remember { mutableStateOf<Perfume?>(null) }
    var detailOriginTab by remember { mutableStateOf(Tab.HOME) }
    var showLayerLab by remember { mutableStateOf(false) }
    var layerBase by remember { mutableStateOf<LayeringScent?>(null) }
    var layerTop by remember { mutableStateOf<LayeringScent?>(null) }
    var hasPermission by remember { mutableStateOf(LocationProvider.hasPermission(context)) }

    val catalogueReady by viewModel.catalogueReady.collectAsStateWithLifecycle()
    val catalogueCount by viewModel.catalogueCount.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val weatherLoading by viewModel.weatherLoading.collectAsStateWithLifecycle()
    val locationFallback by viewModel.locationFallback.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    // True when the permission request came from a manual tap (header/pill),
    // so a grant continues into the feedback-rich manual refresh instead of
    // the silent startup path — and a denial doesn't clear the tap's message.
    var permissionRequestedManually by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        hasPermission = granted
        val wasManual = permissionRequestedManually
        permissionRequestedManually = false
        if (granted && wasManual) {
            viewModel.onManualRefresh(hasPermission = true, requestPermission = {})
        } else {
            viewModel.startWithPermission(granted)
            if (!granted && wasManual) {
                // The permission dialog covered the tap-time message; re-post
                // it now that the dialog is dismissed so the user sees why.
                viewModel.onManualRefresh(hasPermission = false, requestPermission = {})
            } else if (!granted) {
                viewModel.consumeMessage()
            }
        }
    }

    // Start with whatever permission state exists; never block UI on the prompt.
    LaunchedEffect(Unit) {
        viewModel.startWithPermission(hasPermission)
    }

    BackHandler(enabled = detailPerfume != null || showLayerLab) {
        if (showLayerLab) { showLayerLab = false; layerBase = null; layerTop = null } else detailPerfume = null
    }

    fun requestLocationPermission(manual: Boolean = false) {
        permissionRequestedManually = manual
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (detailPerfume == null && !showLayerLab) {
                val haptic = LocalHapticFeedback.current
                Column {
                    if (tab == Tab.HOME) {
                        FloatingWeatherPill(
                            weather = weather,
                            weatherLoading = weatherLoading,
                            onRefresh = {
                                viewModel.onManualRefresh(hasPermission) {
                                    requestLocationPermission(manual = true)
                                }
                            }
                        )
                    }
                    // Figma tab bar: translucent canvas, hairline top border,
                    // active icon in a rounded steel-tint pill highlight.
                    Surface(color = MaterialTheme.colorScheme.background.copy(alpha = 0.82f)) {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp)
                                    .padding(top = 8.dp)
                                    .navigationBarsPadding()
                                    .padding(bottom = 6.dp)
                            ) {
                                FigmaTabItem(
                                    label = "Home",
                                    icon = Icons.Rounded.Home,
                                    selected = tab == Tab.HOME,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tab = Tab.HOME
                                    }
                                )
                                FigmaTabItem(
                                    label = "Search",
                                    icon = Icons.Rounded.Search,
                                    selected = tab == Tab.SEARCH,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tab = Tab.SEARCH
                                    }
                                )
                                FigmaTabItem(
                                    label = "Wardrobe",
                                    icon = Icons.AutoMirrored.Rounded.List,
                                    selected = tab == Tab.WARDROBE,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tab = Tab.WARDROBE
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    ) { paddingValues ->
        // No top inset here: each screen pads for the status bar itself
        // (Home's curved header bleeds edge-to-edge behind it). Bottom
        // padding still reserves the floating weather pill + nav bar.
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = paddingValues.calculateBottomPadding())
        ) {
            val contentModifier = Modifier.weight(1f)
            val detail = detailPerfume
            if (showLayerLab) {
                LayeringLabScreen(
                    viewModel = viewModel,
                    weather = weather,
                    initialBase = layerBase,
                    initialTop = layerTop,
                    onBack = { showLayerLab = false; layerBase = null; layerTop = null },
                    modifier = contentModifier
                )
            } else if (detail != null) {
                DetailScreen(
                    perfume = detail,
                    backLabel = when (detailOriginTab) {
                        Tab.HOME -> "Home"
                        Tab.SEARCH -> "Search"
                        Tab.WARDROBE -> "Wardrobe"
                    },
                    weather = weather,
                    viewModel = viewModel,
                    onBack = { detailPerfume = null },
                    onSwitchPerfume = { detailPerfume = it },
                    onLayerWith = { picked ->
                        layerBase = LayeringScent.fromPerfume(picked)
                        layerTop = null
                        showLayerLab = true
                    },
                    modifier = contentModifier
                )
            } else if (tab == Tab.HOME) {
                HomeScreen(
                    viewModel = viewModel,
                    catalogueReady = catalogueReady,
                    catalogueCount = catalogueCount,
                    weather = weather,
                    weatherLoading = weatherLoading,
                    locationFallback = locationFallback,
                    hasLocationPermission = hasPermission,
                    onUseMyLocation = {
                        viewModel.onManualRefresh(hasPermission) {
                            requestLocationPermission(manual = true)
                        }
                    },
                    onRefreshWeather = {
                        if (hasPermission) viewModel.refreshWeather()
                        else viewModel.startWithPermission(false)
                    },
                    onPerfumeClick = { detailOriginTab = tab; detailPerfume = it },
                    onGoToSearch = { tab = Tab.SEARCH },
                    onGoToWardrobe = { tab = Tab.WARDROBE },
                    onWardrobeItemClick = { item ->
                        if (item.perfumeId > 0) {
                            viewModel.findPerfume(item.perfumeId) { found ->
                                if (found != null) {
                                    detailOriginTab = tab
                                    detailPerfume = found
                                }
                            }
                        }
                    },
                    onRemoveWardrobeItem = { viewModel.removeFromWardrobe(it) },
                    modifier = contentModifier
                )
            } else if (tab == Tab.SEARCH) {
                SearchScreen(
                    viewModel = viewModel,
                    catalogueReady = catalogueReady,
                    catalogueCount = catalogueCount,
                    weather = weather,
                    onPerfumeClick = { detailOriginTab = tab; detailPerfume = it },
                    modifier = contentModifier
                )
            } else {
                WardrobeScreen(
                    viewModel = viewModel,
                    weather = weather,
                    onWardrobeItemClick = { item ->
                        if (item.perfumeId > 0) {
                            viewModel.findPerfume(item.perfumeId) { found ->
                                if (found != null) {
                                    detailOriginTab = tab
                                    detailPerfume = found
                                }
                            }
                        }
                    },
                    onOpenLayerLab = {
                        layerBase = null
                        layerTop = null
                        showLayerLab = true
                    },
                    modifier = contentModifier
                )
            }
        }

    }
}

/** Figma tab-bar item: icon in a rounded highlight pill when selected. */
@Composable
private fun RowScope.FigmaTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (selected) scheme.primary else scheme.onSurfaceVariant
    Column(
        Modifier
            .weight(1f)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) scheme.primary.copy(alpha = 0.11f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
            color = tint,
            maxLines = 1
        )
    }
}

/**
 * Floating frosted-glass live-weather pill hovering above the bottom nav bar:
 * 86% alpha mist/periwinkle fill, 1.dp light-catching border, soft shadow.
 * 40.dp circular condition icon + temperature badge left, condition &
 * RealFeel/humidity telemetry center, circular refresh/location button right.
 */
@Composable
private fun FloatingWeatherPill(
    weather: com.fragweather.app.data.Weather?,
    weatherLoading: Boolean,
    onRefresh: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    Surface(
        shape = RoundedCornerShape(50),
        color = scheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                weatherIcon(weather),
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                "${weather?.temperatureC?.roundToInt() ?: "—"}°",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.7).sp,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    weather?.weatherLabel ?: "Reading sky…",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                Text(
                    if (weather != null) {
                        "RealFeel ${weather.apparentTemperatureC.roundToInt()}° · ${weather.humidityPercent}% humidity"
                    } else {
                        "Fetching conditions…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = scheme.surface,
                contentColor = scheme.onSurface,
                border = BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(onClick = onRefresh) {
                    if (weatherLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = scheme.primary
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Refresh weather",
                            tint = scheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun weatherIcon(weather: com.fragweather.app.data.Weather?): androidx.compose.ui.graphics.vector.ImageVector = when {
    weather == null -> Icons.Rounded.Cloud
    weather.weatherCode == 0 && weather.isDay -> Icons.Rounded.WbSunny
    weather.weatherCode == 0 -> Icons.Rounded.NightsStay
    weather.weatherCode in 51..67 || weather.weatherCode in 80..82 -> Icons.Rounded.WaterDrop
    weather.weatherCode >= 95 -> Icons.Rounded.Thunderstorm
    else -> Icons.Rounded.Cloud
}
