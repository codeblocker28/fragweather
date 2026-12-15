package com.fragweather.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fragweather.app.ui.theme.FragWeatherTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Restored About sheet: the Home top-bar Info button opens the sheet and the
 * sheet renders the creator credit, GitHub handle, email, app version and
 * offline-catalogue info. Mirrors HomeScreen's state/conditional wiring.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w400dp-h900dp")
class AboutSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun infoButtonOpensAboutSheetWithRestoredContent() {
        composeRule.setContent {
            FragWeatherTheme {
                var showAbout by remember { mutableStateOf(false) }
                UtilityBar(
                    cityName = "Dhaka",
                    onLocationTap = {},
                    onAdd = {},
                    onInfo = { showAbout = true }
                )
                if (showAbout) {
                    AboutSheetContent(versionName = "1.0.0", onDismiss = { showAbout = false })
                }
            }
        }

        composeRule.onNodeWithContentDescription("About FragWeather").performClick()

        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("About FragWeather").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("About FragWeather").assertIsDisplayed()

        waitUntilText("Crafted by Nazmul Arnob")
        waitUntilText("Reach me")
        waitUntilText(AboutInfo.GITHUB_HANDLE)
        waitUntilText(AboutInfo.EMAIL)
        waitUntilText(AboutInfo.INSTAGRAM_HANDLE)
        waitUntilText(AboutInfo.footer("1.0.0"))
        waitUntilText("Reset wear feedback")
        assertTrue(
            composeRule.onAllNodesWithText("SOMEONE YOU MAY KNOW", substring = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    private fun waitUntilText(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(text).assertIsDisplayed()
    }
}