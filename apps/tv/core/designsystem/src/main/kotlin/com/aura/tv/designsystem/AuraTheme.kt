package com.aura.tv.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val AuraSans = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

val AuraSerif = FontFamily(Font(R.font.instrument_serif_regular, FontWeight.Normal))

@Immutable
data class AuraTypography(
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val overline: TextStyle,
)

private fun AuraTypeSpec.toStyle() = TextStyle(
    fontFamily = if (serif) AuraSerif else AuraSans,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = (tracking / size).em,
    color = AuraColors.OnSurface,
)

val AuraTvTypography = AuraTypography(
    display = AuraTvTypeSpecs.Display.toStyle(),
    headline = AuraTvTypeSpecs.Headline.toStyle(),
    title = AuraTvTypeSpecs.Title.toStyle(),
    body = AuraTvTypeSpecs.Body.toStyle(),
    label = AuraTvTypeSpecs.Label.toStyle(),
    overline = AuraTvTypeSpecs.Overline.toStyle(),
)

val LocalAuraTypography = staticCompositionLocalOf { AuraTvTypography }

/**
 * Charge les images de ressources de façon synchrone (aperçus et tests de captures d'écran).
 * En production, les images passent toujours par Coil (asynchrone, mises en cache).
 */
val LocalSynchronousImages = staticCompositionLocalOf { false }

object AuraTheme {
    val type: AuraTypography
        @Composable get() = LocalAuraTypography.current
}

@Composable
fun AuraTheme(content: @Composable () -> Unit) {
    val scheme = darkColorScheme(
        primary = AuraColors.OnSurface,
        onPrimary = AuraColors.Background,
        secondary = AuraColors.AccentBright,
        onSecondary = AuraColors.OnSurface,
        background = AuraColors.Background,
        onBackground = AuraColors.OnSurface,
        surface = AuraColors.Surface,
        onSurface = AuraColors.OnSurface,
        surfaceVariant = AuraColors.SurfaceRaised,
        onSurfaceVariant = AuraColors.OnSurfaceMuted,
        border = AuraColors.FocusRing,
        error = AuraColors.Error,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalAuraTypography provides AuraTvTypography, content = content)
    }
}
