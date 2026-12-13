package com.aura.tv.ui.player

import com.aura.tv.ui.common.tryRequestFocus
import android.view.KeyEvent as AndroidKeyEvent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.DemoBadge
import com.aura.tv.model.Formatting
import java.util.Locale

@Composable
fun PlayerControls(
    info: PlayerInfo?,
    state: PlayerUiState,
    seekBarFocus: FocusRequester,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenPanel: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        // Voiles haut et bas : lisibilité sans assombrir toute l'image.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to AuraColors.Scrim.copy(alpha = 0.75f),
                    0.25f to AuraColors.Scrim.copy(alpha = 0f),
                    0.6f to AuraColors.Scrim.copy(alpha = 0f),
                    1f to AuraColors.Scrim.copy(alpha = 0.9f),
                ),
            ),
        )
        Column(Modifier.align(Alignment.TopStart).padding(start = AuraTvMetrics.SafeHorizontal, top = 32.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (info?.isDemo == true) {
                    DemoBadge()
                    Spacer(Modifier.width(10.dp))
                }
                info?.overline?.let { Text(it.uppercase(), style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted) }
            }
            Spacer(Modifier.height(6.dp))
            Text(info?.title.orEmpty(), style = AuraTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 30.dp),
        ) {
            if (info?.isLive == true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(AuraColors.Error))
                    Spacer(Modifier.width(8.dp))
                    Text("EN DIRECT", style = AuraTheme.type.overline)
                }
                Spacer(Modifier.height(16.dp))
                // Pas de recherche temporelle en direct : le focus va directement sur la lecture/pause.
                SeekBar(state, seekBarFocus, enabled = false, onTogglePlay = onTogglePlay, onSeek = {})
            } else {
                SeekBar(state, seekBarFocus, enabled = true, onTogglePlay = onTogglePlay, onSeek = onSeek)
                Spacer(Modifier.height(8.dp))
                Row {
                    Text(Formatting.clock(state.position), style = AuraTheme.type.label)
                    Spacer(Modifier.weight(1f))
                    Text("-" + Formatting.clock((state.duration - state.position).coerceAtLeast(0)), style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AuraButton(
                    text = if (state.isPlaying) "Pause" else "Lecture",
                    icon = if (state.isPlaying) AuraIcons.Pause else AuraIcons.Play,
                    onClick = onTogglePlay,
                )
                AuraButton(text = "Audio et sous-titres", icon = AuraIcons.Audio, onClick = onOpenPanel, modifier = Modifier.testTag("tracksButton"))
                Spacer(Modifier.weight(1f))
                Text("OK  lecture / pause     ◀ ▶  10 s", style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
            }
        }
    }
}

/**
 * Barre de progression focalisable : ◀ ▶ = −/+10 s, OK = lecture/pause.
 * Désactivée (non déplaçable) pour le direct.
 */
@Composable
private fun SeekBar(
    state: PlayerUiState,
    focus: FocusRequester,
    enabled: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val fraction = if (state.duration > 0) state.position.toFloat() / state.duration else 0f
    val buffered = if (state.duration > 0) state.buffered.toFloat() / state.duration else 0f
    Box(
        Modifier
            .fillMaxWidth()
            .height(20.dp)
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                state.lastInteraction++
                when (e.key.nativeKeyCode) {
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> { if (enabled) onSeek(-10_000); enabled }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> { if (enabled) onSeek(10_000); enabled }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER -> { onTogglePlay(); true }
                    else -> false
                }
            }
            .focusable()
            .testTag("seekBar"),
        contentAlignment = Alignment.CenterStart,
    ) {
        val h = if (focused) 6.dp else 4.dp
        Box(Modifier.fillMaxWidth().height(h).clip(RoundedCornerShape(h)).background(AuraColors.OnSurface.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(buffered.coerceIn(0f, 1f)).background(AuraColors.OnSurface.copy(alpha = 0.35f)))
            Box(Modifier.fillMaxHeight().fillMaxWidth(if (enabled) fraction.coerceIn(0f, 1f) else 1f).background(AuraColors.OnSurface))
        }
        if (enabled && focused) {
            // Curseur : visible seulement au focus.
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.fillMaxWidth(fraction.coerceIn(0f, 0.995f)))
                Box(Modifier.size(16.dp).clip(CircleShape).background(AuraColors.OnSurface))
            }
        }
    }
}

private data class TrackOption(val label: String, val detail: String?, val selected: Boolean, val supported: Boolean, val apply: () -> Unit)

/** Panneau latéral : pistes audio, sous-titres, format d'image. */
@OptIn(UnstableApi::class)
@Composable
fun TrackPanel(
    player: Player,
    tracksVersion: Int,
    contentScale: ContentScale,
    onContentScale: (ContentScale) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    /** Choix mémorisés pour les lectures suivantes (`null` = sous-titres désactivés). */
    onAudioLanguage: (String?) -> Unit = {},
    onTextLanguage: (String?) -> Unit = {},
) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.tryRequestFocus() }

    @Suppress("UNUSED_EXPRESSION") tracksVersion // recomposition quand les pistes changent
    val tracks = player.currentTracks
    fun languageName(code: String?): String =
        code?.let { Locale.forLanguageTag(it).getDisplayLanguage(Locale.FRENCH).replaceFirstChar(Char::titlecase) }?.ifBlank { null } ?: "Inconnue"

    val audio = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { group ->
        (0 until group.length).map { i ->
            val f = group.getTrackFormat(i)
            val codec = f.sampleMimeType?.substringAfter('/')?.uppercase()
            val channels = when (f.channelCount) { 1 -> "Mono"; 2 -> "Stéréo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }
            TrackOption(
                label = f.label ?: languageName(f.language),
                detail = listOfNotNull(codec, channels, if (!group.isTrackSupported(i)) "non pris en charge" else null).joinToString(" · "),
                selected = group.isTrackSelected(i),
                supported = group.isTrackSupported(i),
                apply = {
                    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                        .build()
                    f.language?.let(onAudioLanguage)
                },
            )
        }
    }
    val textGroups = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }
    val textDisabled = C.TRACK_TYPE_TEXT in player.trackSelectionParameters.disabledTrackTypes || textGroups.none { it.isSelected }
    val subtitles = listOf(
        TrackOption("Désactivés", null, textDisabled, true) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            onTextLanguage(null)
        },
    ) + textGroups.flatMap { group ->
        (0 until group.length).map { i ->
            val f = group.getTrackFormat(i)
            TrackOption(f.label ?: languageName(f.language), null, group.isTrackSelected(i), group.isTrackSupported(i)) {
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i))
                    .build()
                onTextLanguage(f.language)
            }
        }
    }
    val ratio = listOf(
        TrackOption("Adapter à l'écran", "Image entière", contentScale == ContentScale.Fit, true) { onContentScale(ContentScale.Fit) },
        TrackOption("Remplir l'écran", "Bords rognés", contentScale == ContentScale.Crop, true) { onContentScale(ContentScale.Crop) },
    )

    LazyColumn(
        modifier
            .fillMaxHeight()
            .width(340.dp)
            .background(AuraColors.Surface.copy(alpha = 0.96f))
            .testTag("trackPanel"),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        var isFirst = true
        listOf("Audio" to audio, "Sous-titres" to subtitles, "Format d'image" to ratio).forEach { (title, options) ->
            if (options.isEmpty()) return@forEach
            item(key = "h_$title") {
                Text(title.uppercase(), style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 12.dp))
            }
            options.forEachIndexed { index, option ->
                val requester = if (isFirst) first else null
                isFirst = false
                item(key = "${title}_$index") { TrackRow(option, requester) }
            }
        }
    }
}

@Composable
private fun TrackRow(option: TrackOption, focus: FocusRequester?) {
    Surface(
        onClick = { if (option.supported) option.apply() },
        modifier = Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AuraColors.Surface.copy(alpha = 0f),
            contentColor = if (option.supported) AuraColors.OnSurface else AuraColors.OnSurfaceMuted,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                if (option.selected) Icon(AuraIcons.Check, contentDescription = "Sélectionné", modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(option.label, style = AuraTheme.type.label, color = LocalContentColor.current)
                if (!option.detail.isNullOrBlank()) Text(option.detail, style = AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
fun PlayerError(message: String, onRetry: () -> Unit, onExit: () -> Unit) {
    val retry = remember { FocusRequester() }
    LaunchedEffect(Unit) { retry.tryRequestFocus() }
    Box(Modifier.fillMaxSize().background(AuraColors.Background.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Lecture impossible", style = AuraTheme.type.headline)
            Spacer(Modifier.height(10.dp))
            Text(message, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AuraButton("Réessayer", onRetry, Modifier.focusRequester(retry), icon = AuraIcons.Restart)
                AuraButton("Retour", onExit)
            }
        }
    }
}
