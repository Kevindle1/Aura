package com.aura.tv.ui.player

import com.aura.tv.ui.common.tryRequestFocus
import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.model.MediaId
import com.aura.tv.model.WatchProgress
import com.aura.tv.ui.LocalAppContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SEEK_STEP_MS = 10_000L
private const val SAVE_INTERVAL_MS = 10_000L

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(id: MediaId, resume: Boolean, onExit: () -> Unit) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val info by produceState<PlayerInfo?>(null, id) { value = resolvePlayerInfo(container.catalog, id) }
    val uri by produceState<String?>(null, id) { value = container.catalog.playbackUri(id) }

    val player = remember {
        ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(SEEK_STEP_MS)
            .setSeekForwardIncrementMs(SEEK_STEP_MS)
            .build()
    }
    val state = remember { PlayerUiState() }

    fun saveProgress() {
        val duration = player.duration
        if (info?.isLive == true || duration == C.TIME_UNSET || duration <= 0) return
        val p = WatchProgress(id, player.currentPosition, duration, System.currentTimeMillis())
        scope.launch { container.progress.save(p) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { state.isPlaying = isPlaying }
            override fun onPlaybackStateChanged(playbackState: Int) {
                state.buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) state.controlsVisible = true
            }
            override fun onPlayerError(error: PlaybackException) { state.error = PlaybackErrorMessage.from(error) }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { state.tracksVersion++ }
        }
        player.addListener(listener)
        onDispose {
            saveProgress()
            player.removeListener(listener)
            player.release()
        }
    }

    // Préparation : reprise à la dernière position si demandée.
    LaunchedEffect(uri) {
        val source = uri ?: return@LaunchedEffect
        player.setMediaItem(Media3Item.fromUri(source))
        if (resume) container.progress.get(id)?.takeIf { it.isResumable }?.let { player.seekTo(it.positionMillis) }
        player.prepare()
        player.playWhenReady = true
    }

    // Sauvegarde périodique (une coupure de courant ne fait perdre que quelques secondes).
    LaunchedEffect(player) {
        while (true) {
            delay(SAVE_INTERVAL_MS)
            if (player.isPlaying) saveProgress()
        }
    }

    // Position affichée : rafraîchie seulement quand les commandes sont visibles.
    LaunchedEffect(state.controlsVisible) {
        while (state.controlsVisible) {
            state.position = player.currentPosition.coerceAtLeast(0)
            state.duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0
            state.buffered = player.bufferedPosition
            delay(250)
        }
    }

    // Masquage automatique des commandes pendant la lecture.
    LaunchedEffect(state.controlsVisible, state.lastInteraction, state.isPlaying, state.panelOpen) {
        if (state.controlsVisible && state.isPlaying && !state.panelOpen) {
            delay(com.aura.tv.designsystem.AuraMotion.ControlsAutoHideMillis.toLong())
            state.controlsVisible = false
        }
    }

    val root = remember { FocusRequester() }
    val seekBar = remember { FocusRequester() }
    LaunchedEffect(state.controlsVisible, state.panelOpen) {
        delay(16)
        when {
            state.panelOpen -> Unit
            state.controlsVisible -> seekBar.tryRequestFocus()
            else -> root.tryRequestFocus()
        }
    }

    BackHandler {
        when {
            state.panelOpen -> state.panelOpen = false
            state.controlsVisible && state.error == null -> state.controlsVisible = false
            else -> onExit()
        }
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause() else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    val presentation = rememberPresentationState(player)
    Box(
        Modifier
            .fillMaxSize()
            .background(AuraColors.Background)
            .focusRequester(root)
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                state.lastInteraction++
                when (event.key.nativeKeyCode) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlay(); state.controlsVisible = true; true }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> { player.play(); true }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> { player.pause(); state.controlsVisible = true; true }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { player.seekForward(); state.controlsVisible = true; true }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> { player.seekBack(); state.controlsVisible = true; true }
                    else -> if (!state.controlsVisible && state.error == null) {
                        when (event.key.nativeKeyCode) {
                            AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER -> togglePlay()
                            AndroidKeyEvent.KEYCODE_DPAD_LEFT -> if (info?.isLive != true) player.seekBack()
                            AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> if (info?.isLive != true) player.seekForward()
                        }
                        state.controlsVisible = true
                        true
                    } else {
                        false
                    }
                }
            }
            .focusable()
            .testTag("player"),
    ) {
        PlayerSurface(
            player = player,
            surfaceType = SURFACE_TYPE_SURFACE_VIEW,
            modifier = Modifier
                .resizeWithContentScale(state.contentScale, presentation.videoSizeDp)
                .align(Alignment.Center),
        )
        if (presentation.coverSurface) Box(Modifier.fillMaxSize().background(AuraColors.Background))

        if (state.buffering && state.error == null) LoadingRing(Modifier.align(Alignment.Center).size(44.dp))

        AnimatedVisibility(
            visible = state.controlsVisible && state.error == null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(260)),
        ) {
            PlayerControls(
                info = info,
                state = state,
                seekBarFocus = seekBar,
                onTogglePlay = ::togglePlay,
                onSeek = { delta -> player.seekTo((player.currentPosition + delta).coerceIn(0, player.duration.coerceAtLeast(0))) },
                onOpenPanel = { state.panelOpen = true },
            )
        }

        if (state.panelOpen) {
            TrackPanel(
                player = player,
                tracksVersion = state.tracksVersion,
                contentScale = state.contentScale,
                onContentScale = { state.contentScale = it },
                onClose = { state.panelOpen = false },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        state.error?.let { message ->
            PlayerError(
                message = message,
                onRetry = {
                    state.error = null
                    player.prepare()
                    player.play()
                },
                onExit = onExit,
            )
        }
    }
}

/** État d'interface du lecteur (indépendant de l'instance ExoPlayer). */
class PlayerUiState {
    var isPlaying by mutableStateOf(false)
    var buffering by mutableStateOf(true)
    var controlsVisible by mutableStateOf(true)
    var panelOpen by mutableStateOf(false)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var buffered by mutableLongStateOf(0L)
    var lastInteraction by mutableIntStateOf(0)
    var tracksVersion by mutableIntStateOf(0)
    var contentScale by mutableStateOf(ContentScale.Fit)
    var error by mutableStateOf<String?>(null)
}

/**
 * Messages d'erreur lisibles. On n'affiche JAMAIS le message brut de l'exception :
 * il peut contenir l'URL du flux, donc des identifiants de source (SECURITY.md §2).
 */
object PlaybackErrorMessage {
    fun from(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        -> "Impossible de joindre la source. Vérifiez la connexion du téléviseur."
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        -> "Ce contenu n'est plus disponible auprès de la source."
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        -> "Ce format vidéo n'est pas pris en charge par ce téléviseur."
        else -> "La lecture a été interrompue."
    } + "  (${error.errorCodeName})"
}

@Composable
private fun LoadingRing(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "loading")
    val angle by transition.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "angle")
    Canvas(modifier) {
        val stroke = 3.dp.toPx()
        drawArc(
            color = AuraColors.OnSurface.copy(alpha = 0.85f),
            startAngle = angle,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}
