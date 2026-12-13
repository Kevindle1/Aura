package com.aura.tv.ui.live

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraImage
import com.aura.tv.designsystem.components.ProgressLine
import com.aura.tv.designsystem.components.SingleLineText
import com.aura.tv.model.Channel
import com.aura.tv.model.currentProgram
import com.aura.tv.model.nextProgram
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.common.localTime
import com.aura.tv.ui.common.rememberEntryFocus
import com.aura.tv.ui.shell.LocalAllowFocusGrab
import com.aura.tv.ui.shell.LocalNow
import com.aura.tv.ui.shell.TopBarHeight

@Composable
fun LiveScreen(navigator: AuraNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val channels by produceState<List<Channel>?>(null) { value = catalog.channels() }
    val loaded = channels ?: return
    if (loaded.isEmpty()) {
        EmptyState("Télévision en direct", "Vos chaînes et le guide des programmes apparaîtront ici une fois une source ajoutée.")
        return
    }
    LiveContent(loaded, navigator)
}

@Composable
fun LiveContent(channels: List<Channel>, navigator: AuraNavigator) {
    var selected by remember { mutableStateOf(channels.first()) }
    val entry = rememberEntryFocus("live", LocalAllowFocusGrab.current)

    Row(Modifier.fillMaxSize().padding(top = TopBarHeight + 12.dp)) {
        LazyColumn(
            modifier = Modifier.width(400.dp).fillMaxHeight().focusRestorer().testTag("channelList"),
            contentPadding = PaddingValues(start = AuraTvMetrics.SafeHorizontal, end = 12.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(channels, key = { it.id.value }) { channel ->
                ChannelRow(
                    channel = channel,
                    onClick = { navigator.play(channel.id, false) },
                    modifier = with(entry) {
                        (if (channel == channels.first()) Modifier.focusRequester(entry.default) else Modifier)
                            .remembered(channel.id.value)
                            .onFocusChanged { if (it.hasFocus) selected = channel }
                    },
                )
            }
        }
        ProgramPanel(selected, Modifier.weight(1f).padding(start = 24.dp, end = AuraTvMetrics.SafeHorizontal, top = 8.dp))
    }
}

@Composable
private fun ChannelLogo(channel: Channel, size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(AuraColors.SurfaceRaised),
        contentAlignment = Alignment.Center,
    ) {
        if (channel.logo != null) {
            AuraImage(channel.logo, channel.name, Modifier.fillMaxSize())
        } else {
            // Monogramme quand le fournisseur ne donne pas de logo.
            Text(
                channel.name.split(' ').take(2).joinToString("") { it.take(1) }.uppercase(),
                style = AuraTheme.type.label,
                color = LocalContentColor.current,
            )
        }
    }
}

@Composable
private fun ChannelRow(channel: Channel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val now = LocalNow.current
    val program = channel.currentProgram(now)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(64.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AuraColors.Surface.copy(alpha = 0f),
            contentColor = AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                channel.number.toString(),
                style = AuraTheme.type.label,
                color = LocalContentColor.current.copy(alpha = 0.6f),
                modifier = Modifier.width(28.dp),
            )
            ChannelLogo(channel, 40.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                SingleLineText(channel.name, AuraTheme.type.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = LocalContentColor.current)
                SingleLineText(program?.title ?: "Programme indisponible", AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.7f))
                if (program != null) {
                    Spacer(Modifier.height(5.dp))
                    ProgressLine(program.progress(now), Modifier.fillMaxWidth(), height = 2.dp, track = LocalContentColor.current.copy(alpha = 0.18f))
                }
            }
        }
    }
}

@Composable
private fun ProgramPanel(channel: Channel, modifier: Modifier = Modifier) {
    val now = LocalNow.current
    val current = channel.currentProgram(now)
    val next = channel.nextProgram(now)
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(AuraTvMetrics.CornerRadius))) {
            AuraImage(current?.image, current?.title, Modifier.fillMaxSize())
            Box(
                Modifier.align(Alignment.TopStart).padding(12.dp).clip(RoundedCornerShape(4.dp))
                    .background(AuraColors.Scrim.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 3.dp),
            ) { Text("EN DIRECT", style = AuraTheme.type.overline, color = AuraColors.OnSurface) }
        }
        Spacer(Modifier.height(18.dp))
        if (current != null) {
            Text("${channel.number}  ·  ${channel.name.uppercase()}  ·  ${localTime(current.startMillis)} – ${localTime(current.endMillis)}", style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted)
            Spacer(Modifier.height(6.dp))
            Text(current.title, style = AuraTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Text(current.synopsis, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (next != null) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("À SUIVRE", style = AuraTheme.type.overline, color = AuraColors.AccentBright)
                Spacer(Modifier.width(12.dp))
                Text("${localTime(next.startMillis)}  ${next.title}", style = AuraTheme.type.label, color = AuraColors.OnSurface.copy(alpha = 0.85f), maxLines = 1)
            }
        }
    }
}
