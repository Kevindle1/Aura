package com.aura.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.AuraImage
import com.aura.tv.designsystem.components.ProgressLine
import com.aura.tv.designsystem.components.SingleLineText
import com.aura.tv.model.Channel
import com.aura.tv.model.Episode
import com.aura.tv.model.MediaId
import com.aura.tv.model.currentProgram
import com.aura.tv.ui.common.tryRequestFocus
import com.aura.tv.ui.shell.LocalNow

/** Carte « Épisode suivant » avec compte à rebours (fin d'épisode). */
@Composable
fun NextEpisodeCard(
    episode: Episode,
    seriesTitle: String?,
    secondsLeft: Int,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val play = remember { FocusRequester() }
    LaunchedEffect(episode.id) { withFrameNanos { }; play.tryRequestFocus() }
    Row(
        modifier
            .width(720.dp)
            .clip(RoundedCornerShape(AuraTvMetrics.CornerRadius))
            .background(AuraColors.Surface.copy(alpha = 0.96f))
            .padding(18.dp)
            .testTag("nextEpisode"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(240.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(AuraColors.SurfaceRaised)) {
            AuraImage(episode.still, episode.title, Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (secondsLeft > 0) "ÉPISODE SUIVANT DANS $secondsLeft S" else "ÉPISODE SUIVANT",
                style = AuraTheme.type.overline, color = AuraColors.AccentBright,
                modifier = Modifier.testTag("nextCountdown"),
            )
            Spacer(Modifier.height(6.dp))
            SingleLineText(episode.title, AuraTheme.type.title)
            SingleLineText(
                listOfNotNull(seriesTitle, episode.code).joinToString("  ·  "),
                AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AuraButton("Lire maintenant", onPlayNow, Modifier.focusRequester(play).testTag("playNext"), icon = AuraIcons.Play)
                AuraButton("Annuler", onCancel, Modifier.testTag("cancelNext"))
            }
        }
    }
}

/** Liste des chaînes par-dessus la vidéo (touche ◀ en direct) : OK change de chaîne. */
@Composable
fun ChannelListOverlay(
    channels: List<Channel>,
    current: MediaId,
    onTune: (Channel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = LocalNow.current
    val startIndex = channels.indexOfFirst { it.id == current }.coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex - 3).coerceAtLeast(0))
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; focus.tryRequestFocus() }
    Box(
        modifier
            .fillMaxHeight()
            .width(620.dp)
            .background(Brush.horizontalGradient(listOf(AuraColors.Scrim.copy(alpha = 0.96f), AuraColors.Scrim.copy(alpha = 0.85f), AuraColors.Scrim.copy(alpha = 0f))))
            .testTag("miniGuide"),
    ) {
        Column(Modifier.padding(start = AuraTvMetrics.SafeHorizontal, top = 36.dp)) {
            Text("CHAÎNES", style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted)
            Spacer(Modifier.height(12.dp))
            LazyColumn(
                state = list,
                modifier = Modifier.width(470.dp),
                contentPadding = PaddingValues(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(channels, key = { _, c -> c.id.value }) { i, channel ->
                    val program = channel.currentProgram(now)
                    val playing = channel.id == current
                    Surface(
                        onClick = { onTune(channel) },
                        modifier = Modifier.fillMaxWidth().height(62.dp)
                            .then(if (i == startIndex) Modifier.focusRequester(focus) else Modifier)
                            .testTag("miniChannel_${channel.number}"),
                        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = if (playing) AuraColors.Accent.copy(alpha = 0.55f) else AuraColors.Surface.copy(alpha = 0f),
                            contentColor = AuraColors.OnSurface,
                            focusedContainerColor = AuraColors.OnSurface,
                            focusedContentColor = AuraColors.Background,
                        ),
                    ) {
                        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                channel.number.toString(),
                                style = AuraTheme.type.title.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                                color = LocalContentColor.current,
                                modifier = Modifier.width(64.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                SingleLineText(channel.name, AuraTheme.type.label.copy(fontWeight = FontWeight.SemiBold), color = LocalContentColor.current)
                                SingleLineText(program?.title ?: "Programme indisponible", AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.7f))
                                if (program != null) {
                                    Spacer(Modifier.height(4.dp))
                                    ProgressLine(program.progress(now), Modifier.fillMaxWidth(), height = 2.dp, track = LocalContentColor.current.copy(alpha = 0.18f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
