package com.fragweather.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Figma design tokens (source: C:\Projects\fragweather-figma-ref,
 * src/index.css @theme + glass utilities). The React prototype is the
 * visual reference; these values are the single source of truth ported
 * into Compose. Dark-mode counterparts stay in Theme.kt (the Figma
 * prototype is light-only).
 */
object Figma {
    /** App canvas — `--color-canvas`. */
    val Canvas = Color(0xFFF7F8FC)
    /** Primary ink — `--color-ink`. */
    val Ink = Color(0xFF1A2238)
    /** Secondary text — `--color-muted`. */
    val Muted = Color(0xFF5A657D)
    /** Slate-indigo brand/steel — `--color-steel`. */
    val Steel = Color(0xFF3B5284)
    /** Sage-teal accent (suitability ring, positive signals) — `--color-sage`. */
    val Sage = Color(0xFF2E7D6B)
    /** Hairline border — `--color-line` rgba(26,34,56,0.08). */
    val Line = Color(0x141A2238)
    /** Frosted glass surface — `.glass` rgba(255,255,255,0.78) + blur(16px). */
    val Glass = Color(0xC8FFFFFF)
    /** Raised frosted glass — `.glass-raised` rgba(255,255,255,0.88) + soft shadow. */
    val GlassRaised = Color(0xE0FFFFFF)
    /** Rating-star gold (Detail/Search stars in the Figma screens). */
    val Gold = Color(0xFFC2953E)
    /** Light periwinkle used for wordmark accents in the prototype. */
    val PeriwinkleLight = Color(0xFFAFC2EC)
    /** Deep steel variant (pressed states). */
    val SteelDark = Color(0xFF344A78)
}
