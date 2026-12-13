package com.aura.tv.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraMotion
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.model.ImageRef

private val CardShape = RoundedCornerShape(AuraTvMetrics.CornerRadius)

/** Liseré de focus AURA : blanc cassé, 2 dp, légèrement décalé à l'extérieur de la carte. */
@Composable
private fun focusBorder(shape: androidx.compose.ui.graphics.Shape = CardShape) = ClickableSurfaceDefaults.border(
    focusedBorder = Border(
        border = BorderStroke(AuraTvMetrics.FocusRingWidth, AuraColors.FocusRing),
        inset = -AuraTvMetrics.FocusRingGap,
        shape = RoundedCornerShape(AuraTvMetrics.CornerRadius + AuraTvMetrics.FocusRingGap),
    ),
)

@Composable
private fun cardColors() = ClickableSurfaceDefaults.colors(
    containerColor = AuraColors.Surface,
    focusedContainerColor = AuraColors.Surface,
    pressedContainerColor = AuraColors.Surface,
    contentColor = AuraColors.OnSurface,
    focusedContentColor = AuraColors.OnSurface,
)

/** Affiche 2:3 ; le titre apparaît sous l'affiche au focus (sans décaler la mise en page). */
@Composable
fun PosterCard(
    title: String,
    poster: ImageRef?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    width: Dp = AuraTvMetrics.PosterWidth,
    onFocused: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val labelAlpha by animateFloatAsState(if (focused) 1f else 0f, tween(AuraMotion.StandardMillis), label = "posterLabel")
    Column(modifier.width(width)) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .width(width)
                .height(width * 1.5f)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(CardShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = AuraTvMetrics.FocusScaleFloat),
            border = focusBorder(),
            colors = cardColors(),
            glow = ClickableSurfaceDefaults.glow(),
        ) {
            AuraImage(
                ref = poster,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                fallback = { FallbackPoster(title, Modifier.fillMaxSize()) },
            )
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.alpha(labelAlpha)) {
            SingleLineText(title, AuraTheme.type.label.copy(color = AuraColors.OnSurface))
            SingleLineText(subtitle ?: " ", AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
        }
    }
}

/** Vignette 16:9 : reprise de lecture, épisodes, programmes. */
@Composable
fun LandscapeCard(
    title: String,
    image: ImageRef?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    progress: Float? = null,
    overline: String? = null,
    width: Dp = AuraTvMetrics.LandscapeWidth,
    onFocused: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier.width(width)) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .width(width)
                .height(width * 9f / 16f)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(CardShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = AuraTvMetrics.FocusScaleFloat),
            border = focusBorder(),
            colors = cardColors(),
        ) {
            AuraImage(
                ref = image,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                fallback = { FallbackPoster(title, Modifier.fillMaxSize()) },
            )
            if (progress != null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, AuraColors.Scrim.copy(alpha = 0.75f)))),
                )
                ProgressLine(
                    fraction = progress,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 9.dp)
                        .fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (overline != null) {
            SingleLineText(overline.uppercase(), AuraTheme.type.overline, color = AuraColors.AccentBright)
            Spacer(Modifier.height(2.dp))
        }
        SingleLineText(title, AuraTheme.type.label, color = if (focused) AuraColors.OnSurface else AuraColors.OnSurface.copy(alpha = 0.82f))
        if (subtitle != null) SingleLineText(subtitle, AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
    }
}

/** Fine barre de progression, accent vert. */
@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 3.dp, track: Color = AuraColors.OnSurface.copy(alpha = 0.22f)) {
    Box(modifier.height(height).clip(RoundedCornerShape(height)).background(track)) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(AuraColors.OnSurface),
        )
    }
}

/** Bouton d'action en pilule. Au focus : plein blanc cassé, texte noir (contraste maximal à distance). */
@Composable
fun AuraButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    secondaryText: String? = null,
) {
    val shape = RoundedCornerShape(50)
    Surface(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AuraColors.OnSurface.copy(alpha = 0.14f),
            contentColor = AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
            pressedContainerColor = AuraColors.OnSurface.copy(alpha = 0.85f),
            pressedContentColor = AuraColors.Background,
        ),
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .padding(start = if (icon != null) 18.dp else 24.dp, end = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(text, style = AuraTheme.type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = LocalContentColor.current)
            if (secondaryText != null) {
                Spacer(Modifier.width(10.dp))
                Text(secondaryText, style = AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.7f))
            }
        }
    }
}

/** Mention « DÉMO » : obligatoire sur tout contenu de démonstration (cahier des charges §7). */
@Composable
fun DemoBadge(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .background(AuraColors.Accent)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text("DÉMO", style = AuraTheme.type.overline, color = AuraColors.OnSurface)
    }
}

/** Titre de rangée. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = AuraTheme.type.title, modifier = modifier)
}

/** Puce de filtre (genres, saisons). Sélectionnée : accent vert ; focalisée : blanc cassé. */
@Composable
fun AuraChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Pastille de couleur avant le texte (ex. couleur d'une plateforme). */
    dot: Color? = null,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(34.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) AuraColors.Accent else AuraColors.OnSurface.copy(alpha = 0.08f),
            contentColor = if (selected) AuraColors.OnSurface else AuraColors.OnSurfaceMuted,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.fillMaxHeight().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) {
                Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(dot))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = AuraTheme.type.label, color = LocalContentColor.current)
        }
    }
}

/**
 * Carte de chaîne du carrousel de l'accueil (façon box opérateur) : le logo sur fond neutre,
 * le numéro et le programme en cours dessous. Sans logo, le nom de la chaîne en tient lieu.
 */
@Composable
fun ChannelLogoCard(
    number: Int,
    name: String,
    logo: ImageRef?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    program: String? = null,
    progress: Float? = null,
    onFocused: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    val width = 200.dp
    Column(modifier.width(width)) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .width(width)
                .height(112.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = ClickableSurfaceDefaults.shape(CardShape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = AuraTvMetrics.FocusScaleFloat),
            border = focusBorder(),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = AuraColors.SurfaceRaised,
                focusedContainerColor = AuraColors.OnSurface,
                pressedContainerColor = AuraColors.OnSurface,
                contentColor = AuraColors.OnSurface,
                focusedContentColor = AuraColors.Background,
            ),
        ) {
            val nameFallback: @Composable () -> Unit = {
                Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Text(
                        name,
                        style = AuraTheme.type.title,
                        color = androidx.tv.material3.LocalContentColor.current,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
            if (logo != null) {
                AuraImage(
                    ref = logo,
                    contentDescription = name,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 18.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    fallback = nameFallback,
                )
            } else nameFallback()
            if (progress != null) {
                ProgressLine(
                    fraction = progress,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth(),
                    height = 2.dp,
                    track = (if (focused) AuraColors.Background else AuraColors.OnSurface).copy(alpha = 0.18f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        SingleLineText(
            "$number  ·  $name",
            AuraTheme.type.label,
            color = if (focused) AuraColors.OnSurface else AuraColors.OnSurface.copy(alpha = 0.82f),
        )
        if (program != null) SingleLineText(program, AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
    }
}
