package com.aura.tv.ui.common

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.sources.SourceState
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.shell.TopBarHeight
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Version du catalogue visible : change quand une synchronisation se termine, quand une catégorie
 * est masquée ou quand le contrôle parental est déverrouillé. Les écrans s'en servent comme clé
 * pour se recharger d'eux-mêmes (pas d'écran figé après un import).
 */
@Composable
fun rememberCatalogVersion(): Any {
    val container = LocalAppContainer.current
    val sources by (container.sources?.sources ?: remember { MutableStateFlow(emptyList<SourceState>()) }).collectAsState()
    val filter = container.catalogPrefs?.state?.collectAsState()?.value
    val unlocked = container.parental?.unlocked?.collectAsState()?.value
    return Triple(sources.map { System.identityHashCode(it.snapshot) }, filter?.copy(favoriteChannels = emptyList()), unlocked)
}

/** Bloc de chargement qui « respire » doucement (pas de scintillement agressif à 3 m). */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, radius: Dp = 8.dp) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(0.35f, 0.7f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "alpha")
    Box(modifier.graphicsLayer { this.alpha = alpha }.clip(RoundedCornerShape(radius)).background(AuraColors.SurfaceRaised))
}

/** Grille d'affiches en cours de chargement. */
@Composable
fun PosterGridSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal, top = TopBarHeight + 24.dp)
            .testTag("skeleton"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(5) { SkeletonBlock(Modifier.width(110.dp).height(34.dp), radius = 17.dp) } }
        Spacer(Modifier.height(28.dp))
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 24.dp)) {
                repeat(7) { SkeletonBlock(Modifier.width(150.dp).aspectRatio(2f / 3f), radius = AuraTvMetrics.CornerRadius) }
            }
        }
    }
}

/** Liste de chaînes en cours de chargement. */
@Composable
fun ChannelListSkeleton(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize().padding(start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal, top = TopBarHeight + 60.dp).testTag("skeleton")) {
        Column(Modifier.width(400.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(7) { SkeletonBlock(Modifier.fillMaxWidth().height(58.dp)) }
        }
        Spacer(Modifier.width(24.dp))
        Column(Modifier.weight(1f)) {
            SkeletonBlock(Modifier.fillMaxWidth().aspectRatio(16f / 9f), radius = AuraTvMetrics.CornerRadius)
            Spacer(Modifier.height(18.dp))
            SkeletonBlock(Modifier.width(320.dp).height(28.dp))
        }
    }
}

/**
 * Premier import en cours (aucun catalogue encore disponible) : on montre l'avancement réel
 * plutôt qu'un écran vide. Renvoie `false` si aucune source n'est en cours d'import.
 */
@Composable
fun ImportingState(modifier: Modifier = Modifier): Boolean {
    val container = LocalAppContainer.current
    val manager = container.sources ?: return false
    val sources by manager.sources.collectAsState()
    val importing = sources.filter { it.status == SourceState.Status.SYNCING && it.snapshot == null }
    val indexFlow = (container.catalog as? com.aura.tv.sources.SourcesCatalog)?.indexState
    val index = indexFlow?.collectAsState()?.value
    if (importing.isEmpty()) {
        return when (index) {
            is com.aura.tv.sources.SourcesCatalog.IndexState.Building -> {
                CatalogMessage(
                    title = "Préparation du catalogue",
                    lines = sources.filter { it.snapshot != null }.map { s ->
                        "${s.config.name}  ·  ${s.channelCount} chaînes · ${s.movieCount} films · ${s.seriesCount} séries"
                    },
                    hint = "AURA organise vos titres sur ce téléviseur. Sur un très gros abonnement, cela peut prendre une minute.",
                    progress = true,
                    tag = "preparing",
                    modifier = modifier,
                )
                true
            }
            is com.aura.tv.sources.SourcesCatalog.IndexState.Failed -> {
                CatalogMessage("Catalogue indisponible", listOf(index.message), hint = null, progress = false, tag = "catalogError", modifier = modifier)
                true
            }
            else -> false
        }
    }
    Column(
        modifier.fillMaxSize().padding(48.dp).testTag("importing"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Import en cours", style = AuraTheme.type.headline)
        importing.forEach { s ->
            Text(
                "${s.config.name}  ·  ${s.progress ?: "Connexion…"}",
                style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).widthIn(max = 640.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        SkeletonBlock(Modifier.width(360.dp).height(4.dp), radius = 2.dp)
        Text(
            "Les gros catalogues peuvent prendre une à deux minutes la première fois. Ensuite, AURA démarre instantanément.",
            style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 22.dp).widthIn(max = 560.dp),
        )
    }
    return true
}

@Composable
private fun CatalogMessage(title: String, lines: List<String>, hint: String?, progress: Boolean, tag: String, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(48.dp).testTag(tag),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = AuraTheme.type.headline)
        lines.forEach { line ->
            Text(
                line, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).widthIn(max = 720.dp),
            )
        }
        if (progress) {
            Spacer(Modifier.height(22.dp))
            SkeletonBlock(Modifier.width(360.dp).height(4.dp), radius = 2.dp)
        }
        if (hint != null) {
            Text(
                hint, style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 22.dp).widthIn(max = 560.dp),
            )
        }
    }
}
