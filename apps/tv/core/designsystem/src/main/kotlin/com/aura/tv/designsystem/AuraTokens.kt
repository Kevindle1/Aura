// FICHIER GÉNÉRÉ par scripts/gen-tokens.py depuis packages/design-tokens/tokens.json — ne pas modifier.
package com.aura.tv.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object AuraColors {
    val Background = Color(0xFF080A09)
    val Surface = Color(0xFF141816)
    val SurfaceRaised = Color(0xFF202622)
    val OnSurface = Color(0xFFF4F3EF)
    val OnSurfaceMuted = Color(0xFF9A9F9B)
    val Accent = Color(0xFF244B3C)
    val AccentBright = Color(0xFF547B64)
    val Scrim = Color(0xFF080A09)
    val FocusRing = Color(0xFFF4F3EF)
    val Error = Color(0xFFC8574B)
}

object AuraSpacing {
    val XXS = 4.dp
    val XS = 8.dp
    val S = 12.dp
    val M = 16.dp
    val L = 24.dp
    val XL = 32.dp
    val XXL = 48.dp
    val XXXL = 64.dp
}

object AuraTvMetrics {
    val SafeHorizontal = 48.dp
    val SafeVertical = 27.dp
    val RowGap = 32.dp
    val PosterWidth = 124.dp
    val PosterHeight = 186.dp
    val LandscapeWidth = 196.dp
    val LandscapeHeight = 110.dp
    const val FocusScaleFloat = 1.08f
    val FocusRingWidth = 2.dp
    val FocusRingGap = 3.dp
    val CornerRadius = 6.dp
}

object AuraMotion {
    const val FastMillis = 150
    const val StandardMillis = 220
    const val BackdropCrossfadeMillis = 400
    const val BackdropDebounceMillis = 300
    const val ControlsAutoHideMillis = 4000
}

/** Spécification typographique brute ; le thème la convertit en TextStyle. */
data class AuraTypeSpec(val size: Int, val line: Int, val weight: Int, val serif: Boolean, val tracking: Float)

object AuraTvTypeSpecs {
    val Display = AuraTypeSpec(52, 56, 400, true, -0.5f)
    val Headline = AuraTypeSpec(32, 38, 400, true, -0.2f)
    val Title = AuraTypeSpec(20, 26, 600, false, 0.0f)
    val Body = AuraTypeSpec(16, 24, 400, false, 0.0f)
    val Label = AuraTypeSpec(14, 20, 500, false, 0.1f)
    val Overline = AuraTypeSpec(13, 18, 600, false, 1.6f)
}
