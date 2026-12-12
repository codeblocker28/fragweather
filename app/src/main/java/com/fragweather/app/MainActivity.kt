package com.fragweather.app

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.fragweather.app.ui.FragWeatherApp
import com.fragweather.app.ui.FragWeatherViewModel
import com.fragweather.app.ui.theme.FragWeatherTheme

class MainActivity : ComponentActivity() {

    private val viewModel: FragWeatherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Edge-to-edge content (header bleeds behind the status bar): dark
        // icons on the light mist header, light icons on midnight dark.
        val isDarkTheme = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isDarkTheme
            isAppearanceLightNavigationBars = !isDarkTheme
        }
        setContent {
            FragWeatherTheme {
                Surface(Modifier.fillMaxSize()) {
                    FragWeatherApp(viewModel)
                }
            }
        }
    }
}
