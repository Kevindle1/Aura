package com.aura.tv.ui.common

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import com.aura.tv.designsystem.components.BackdropScrims
import com.aura.tv.model.MediaId
import com.aura.tv.ui.LocalAppContainer
import kotlinx.coroutines.delay

/** Faux dans les tests (Robolectric ne lit pas de vidéo) et quand l'aperçu est désactivé. */
val LocalVideoPreview = staticCompositionLocalOf { true }

/** Réglage « Aperçu vidéo » (activé par défaut). */
class PreviewPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("aura_preview", Context.MODE_PRIVATE)
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) { prefs.edit().putBoolean("enabled", value).apply() }
}

/**
 * Aperçu muet derrière les informations, comme une bande-annonce : après [PREVIEW_DELAY_MS] sur
 * un film ou une chaîne, l'arrière-plan s'anime avec la vidéo de la source de l'utilisateur
 * (vers 20 % du film pour éviter le générique ; le direct pour une chaîne). Il s'arrête dès que
 * le focus bouge, et au bout de [PREVIEW_MAX_MS] pour ménager la connexion.
 * L'adresse du flux n'est jamais journalisée.
 */
@Composable
fun VideoPreview(id: MediaId?, modifier: Modifier = Modifier) {
    if (!LocalVideoPreview.current) return
    val context = LocalContext.current
    val enabled = remember { PreviewPrefs(context).enabled }
    if (!enabled) return
    var target by remember { mutableStateOf<MediaId?>(null) }
    LaunchedEffect(id) {
        target = null
        if (id != null) {
            delay(PREVIEW_DELAY_MS)
            target = id
        }
    }
    target?.let { key(it) { PreviewPlayer(it, modifier) } }
}

@OptIn(UnstableApi::class)
@Composable
private fun PreviewPlayer(id: MediaId, modifier: Modifier) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    var visible by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    DisposableEffect(player) {
        var positioned = false
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && !positioned) {
                    positioned = true
                    val duration = player.duration
                    // Film : on saute le début (logos, générique). Direct : on reste au direct.
                    if (!player.isCurrentMediaItemLive && duration != C.TIME_UNSET && duration > 5 * 60_000L) {
                        player.seekTo(duration / 5)
                    }
                    player.playWhenReady = true
                }
                if (state == Player.STATE_ENDED) visible = false
            }
            override fun onRenderedFirstFrame() { if (positioned) visible = true }
            override fun onPlayerError(error: PlaybackException) { visible = false }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(id) {
        val uri = runCatching { container.catalog.playbackUri(id) }.getOrNull() ?: return@LaunchedEffect
        player.setMediaItem(
            Media3Item.Builder().setUri(uri)
                .apply { if (uri.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8) }
                .build(),
        )
        player.playWhenReady = false
        player.prepare()
        delay(PREVIEW_MAX_MS)
        visible = false
        delay(FADE_MS.toLong())
        player.stop()
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(FADE_MS), label = "preview")
    val presentation = rememberPresentationState(player)
    Box(modifier.fillMaxSize().alpha(alpha).testTag("videoPreview")) {
        PlayerSurface(
            player = player,
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
            modifier = Modifier.resizeWithContentScale(ContentScale.Crop, presentation.videoSizeDp).align(Alignment.Center),
        )
        BackdropScrims()
    }
}

const val PREVIEW_DELAY_MS = 3_000L
private const val PREVIEW_MAX_MS = 60_000L
private const val FADE_MS = 700
