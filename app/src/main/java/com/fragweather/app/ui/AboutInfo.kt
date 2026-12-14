package com.fragweather.app.ui

/**
 * Restored About sheet copy, centralised so the composable and its UI test
 * share one source of truth. The sheet was orphaned during the Figma top-bar
 * port (the trigger button was dropped); the content itself is intact.
 */
internal object AboutInfo {
    const val CREATOR = "Nazmul Arnob"
    const val GITHUB_URL = "https://github.com/codeblocker28"
    const val GITHUB_HANDLE = "@codeblocker28"
    const val EMAIL = "codeblocker28@gmail.com"
    const val MAILTO_URL = "mailto:codeblocker28@gmail.com"
    const val INSTAGRAM_HANDLE = "@arnob_onlypains"
    const val INSTAGRAM_URL = "https://www.instagram.com/arnob_onlypains"
    const val CATALOGUE_COUNT = "140,228"

    /** User-facing version + offline catalogue + weather attribution. */
    fun footer(versionName: String): String =
        "Version $versionName · Offline catalogue: $CATALOGUE_COUNT fragrances · Weather: Open-Meteo"
}