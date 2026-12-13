package com.aura.tv.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.LocalSynchronousImages
import com.aura.tv.model.ImageRef

/**
 * Image AURA : Coil (asynchrone, cache) en usage normal ;
 * chargement synchrone des ressources en aperçu et en test de capture.
 * Sans image, affiche [fallback] — jamais d'image cassée.
 */
@Composable
fun AuraImage(
    ref: ImageRef?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fallback: @Composable () -> Unit = { Box(modifier.background(AuraColors.Surface)) },
) {
    val synchronous = LocalSynchronousImages.current || LocalInspectionMode.current
    when {
        ref == null -> fallback()
        ref is ImageRef.Resource && synchronous -> Image(
            painter = painterResource(ref.resId),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            alignment = alignment,
        )
        else -> {
            // Image distante introuvable (logos et affiches IPTV souvent cassés) : visuel de secours.
            var failed by remember(ref) { mutableStateOf(false) }
            if (failed) fallback()
            else AsyncImage(
                model = when (ref) {
                    is ImageRef.Resource -> ref.resId
                    is ImageRef.Url -> ref.url
                },
                contentDescription = contentDescription,
                modifier = modifier.background(AuraColors.Surface),
                contentScale = contentScale,
                alignment = alignment,
                onError = { failed = true },
            )
        }
    }
}

/** Teinte stable par titre, dans la palette AURA : les affiches de secours ne se ressemblent pas toutes. */
private fun fallbackTint(title: String): androidx.compose.ui.graphics.Color = when (Math.floorMod(title.hashCode(), 4)) {
    0 -> AuraColors.Accent
    1 -> AuraColors.Accent.copy(alpha = 0.6f).compositeOver(AuraColors.SurfaceRaised)
    2 -> AuraColors.AccentBright.copy(alpha = 0.35f).compositeOver(AuraColors.SurfaceRaised)
    else -> AuraColors.SurfaceRaised
}

/**
 * Affiche typographique de secours, utilisée quand les métadonnées n'ont pas d'affiche
 * (cahier des charges §8 : gestion des métadonnées absentes).
 */
@Composable
fun FallbackPoster(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Box(
        modifier
            .background(Brush.verticalGradient(listOf(fallbackTint(title), AuraColors.Surface)))
            .padding(14.dp),
    ) {
        Column(Modifier.align(Alignment.BottomStart)) {
            Box(Modifier.width(18.dp).height(2.dp).background(AuraColors.AccentBright))
            Spacer(Modifier.height(10.dp))
            Text(
                text = title,
                style = AuraTheme.type.headline.copy(fontSize = AuraTheme.type.title.fontSize * 1.15f, lineHeight = AuraTheme.type.title.lineHeight * 1.1f),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, maxLines = 1)
            }
        }
    }
}

/**
 * Fond d'ambiance quand un contenu n'a pas d'image (fréquent en IPTV) : halo vert AURA en haut
 * à droite, jamais un aplat vide ni une image inventée.
 */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(AuraColors.Background)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to AuraColors.Accent.copy(alpha = 0.75f),
                        0.45f to AuraColors.Accent.copy(alpha = 0.22f),
                        1f to AuraColors.Background.copy(alpha = 0f),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.82f, size.height * 0.12f),
                        radius = size.width * 0.62f,
                    ),
                )
            },
    )
}

/** Arrière-plan plein écran avec voiles : lisibilité du texte à gauche et en bas. */
/**
 * Couleur vers laquelle les fonds immersifs se fondent. AURA par défaut ; une page plateforme
 * la remplace par le fond de la plateforme.
 */
val LocalScrimColor = androidx.compose.runtime.staticCompositionLocalOf { AuraColors.Scrim }

@Composable
fun BackdropScrims(modifier: Modifier = Modifier, leftStrength: Float = 0.92f, bottomStrength: Float = 1f) {
    val scrim = LocalScrimColor.current
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    0f to scrim.copy(alpha = leftStrength),
                    0.45f to scrim.copy(alpha = leftStrength * 0.55f),
                    0.75f to scrim.copy(alpha = 0f),
                ),
            )
            .background(
                Brush.verticalGradient(
                    0f to scrim.copy(alpha = 0.35f),
                    0.18f to scrim.copy(alpha = 0f),
                    0.55f to scrim.copy(alpha = 0f),
                    1f to scrim.copy(alpha = bottomStrength),
                ),
            ),
    )
}

@Composable
fun SingleLineText(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = style.color) {
    Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
