package com.aura.tv.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraSans
import com.aura.tv.designsystem.AuraSerif
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.model.Platform

fun Platform.backgroundColor() = Color(background)
fun Platform.accentColor() = Color(accent)

/** Nom de plateforme composé typographiquement (pas de logo officiel embarqué). */
@Composable
fun PlatformWordmark(platform: Platform, size: TextUnit, modifier: Modifier = Modifier, color: Color = platform.accentColor()) {
    val w = platform.wordmark
    Text(
        w.text,
        modifier = modifier,
        maxLines = 1,
        style = TextStyle(
            fontFamily = if (w.serif) AuraSerif else AuraSans,
            fontWeight = when (w.weight) {
                Platform.Wordmark.Weight.Semibold -> FontWeight.SemiBold
                Platform.Wordmark.Weight.Bold -> FontWeight.Bold
                Platform.Wordmark.Weight.Black -> FontWeight.Black
            },
            fontSize = size,
            letterSpacing = w.tracking.em,
            color = color,
            textAlign = TextAlign.Center,
        ),
    )
}

/** Marque AURA (carte « catalogue complet » et en-têtes). */
@Composable
fun AuraWordmark(size: TextUnit, modifier: Modifier = Modifier, color: Color = AuraColors.OnSurface) {
    Text(
        "AURA",
        modifier = modifier,
        style = TextStyle(fontFamily = AuraSerif, fontSize = size, letterSpacing = 0.12.em, color = color),
    )
}

private val PlatformShape = RoundedCornerShape(AuraTvMetrics.CornerRadius + 2.dp)

@Composable
private fun PlatformSurface(
    background: Brush,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    width: Dp,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .width(width)
            .height(width * 9f / 16f)
            .onFocusChanged { if (it.isFocused) onFocused() },
        shape = ClickableSurfaceDefaults.shape(PlatformShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = AuraTvMetrics.FocusScaleFloat),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)), shape = PlatformShape),
            focusedBorder = Border(
                border = BorderStroke(AuraTvMetrics.FocusRingWidth, AuraColors.FocusRing),
                inset = -AuraTvMetrics.FocusRingGap,
                shape = RoundedCornerShape(AuraTvMetrics.CornerRadius + 2.dp + AuraTvMetrics.FocusRingGap),
            ),
        ),
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
    ) {
        Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.Center) { content() }
    }
}

/** Carte plateforme : fond et nom aux couleurs de la plateforme, reconnaissable d'un coup d'œil. */
@Composable
fun PlatformCard(
    platform: Platform,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = AuraTvMetrics.LandscapeWidth,
    onFocused: () -> Unit = {},
) {
    val bg = platform.backgroundColor()
    PlatformSurface(
        background = Brush.verticalGradient(listOf(lerp(bg, Color.White, 0.06f), bg)),
        onClick = onClick,
        onFocused = onFocused,
        width = width,
        modifier = modifier,
    ) {
        PlatformWordmark(platform, size = 22.sp, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

/** Carte AURA : accès au catalogue complet, toutes plateformes et sources confondues. */
@Composable
fun AuraCatalogCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = AuraTvMetrics.LandscapeWidth,
    onFocused: () -> Unit = {},
) {
    PlatformSurface(
        background = Brush.linearGradient(listOf(AuraColors.Accent, AuraColors.Surface)),
        onClick = onClick,
        onFocused = onFocused,
        width = width,
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            AuraWordmark(size = 26.sp)
            Spacer(Modifier.height(2.dp))
            Text("Catalogue complet", style = AuraTheme.type.label, color = AuraColors.OnSurface.copy(alpha = 0.8f))
        }
    }
}

private fun lerp(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

