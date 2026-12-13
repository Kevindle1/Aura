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
import androidx.compose.foundation.layout.Column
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
import com.aura.tv.model.Channel
import com.aura.tv.model.NumberTarget
import com.aura.tv.model.Platform
import com.aura.tv.model.preview
import com.aura.tv.model.resolve
import com.aura.tv.model.zap
import com.aura.tv.ui.live.NumberEntryOverlay
import com.aura.tv.ui.live.rememberNumberEntry
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.key.onPreviewKeyEvent
import com.aura.tv.model.WatchProgress
import com.aura.tv.ui.LocalAppContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SEEK_STEP_MS = 10_000L
private const val SAVE_INTERVAL_MS = 10_000L
private const val LIVE_BANNER_MS = 5_000L
/** Coupures réseau : reconnexions automatiques (2 s, 4 s, 8 s) avant d'afficher l'erreur. */
private const val MAX_AUTO_RETRIES = 3
/** La carte « Épisode suivant » apparaît 25 s avant la fin ; lecture automatique après 10 s. */
private const val NEXT_EPISODE_LEAD_MS = 25_000L
private const val NEXT_EPISODE_COUNTDOWN_S = 10

/**
 * Touches du direct, façon décodeur : ▲ / CH+ chaîne suivante, ▼ / CH− précédente,
 * OK affiche le bandeau puis ouvre audio et sous-titres, ◀ ▶ affichent le bandeau.
 */
private fun onLiveKey(
    keyCode: Int,
    state: PlayerUiState,
    channels: List<Channel>,
    current: MediaId,
    tune: (Channel) -> Unit,
): Boolean {
    when (keyCode) {
        AndroidKeyEvent.KEYCODE_CHANNEL_UP, AndroidKeyEvent.KEYCODE_PAGE_UP, AndroidKeyEvent.KEYCODE_DPAD_UP ->
            channels.zap(current, +1)?.let(tune)
        AndroidKeyEvent.KEYCODE_CHANNEL_DOWN, AndroidKeyEvent.KEYCODE_PAGE_DOWN, AndroidKeyEvent.KEYCODE_DPAD_DOWN ->
            channels.zap(current, -1)?.let(tune)
        AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER ->
            if (state.bannerVisible) state.panelOpen = true else state.bannerVisible = true
        AndroidKeyEvent.KEYCODE_DPAD_LEFT -> state.channelListOpen = true
        AndroidKeyEvent.KEYCODE_DPAD_RIGHT, AndroidKeyEvent.KEYCODE_INFO ->
            state.bannerVisible = true
        else -> return false
    }
    return true
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    id: MediaId,
    resume: Boolean,
    onExit: () -> Unit,
    onOpenPlatform: (Platform) -> Unit = {},
    onOpenGuide: (MediaId) -> Unit = {},
) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // En direct, le zapping change de chaîne sans quitter le lecteur.
    var currentId by remember { mutableStateOf(id) }
    val info by produceState<PlayerInfo?>(null, currentId) { value = resolvePlayerInfo(container.catalog, currentId) }
    val uri by produceState<String?>(null, currentId) { value = container.catalog.playbackUri(currentId) }
    val isLive = info?.isLive == true
    val channels by produceState(emptyList<Channel>(), isLive) {
        if (isLive) value = container.catalog.channels().sortedBy { it.number }
    }
    val currentChannel = channels.firstOrNull { it.id == currentId }

    val playerPrefs = remember { PlayerPrefs(context) }
    val player = remember {
        ExoPlayer.Builder(context)
            .setSeekBackIncrementMs(SEEK_STEP_MS)
            .setSeekForwardIncrementMs(SEEK_STEP_MS)
            .build()
            .also { it.trackSelectionParameters = playerPrefs.applyTo(it.trackSelectionParameters) }
    }
    val state = remember { PlayerUiState() }

    // Épisode suivant de la série (null pour un film, le direct ou le dernier épisode).
    val next by produceState<Pair<com.aura.tv.model.Episode, String?>?>(null, currentId) {
        value = null
        val ep = container.catalog.episode(currentId) ?: return@produceState
        val series = container.catalog.seriesById(ep.seriesId) ?: return@produceState
        val all = series.seasons.flatMap { it.episodes }
        value = all.getOrNull(all.indexOfFirst { it.id == ep.id } + 1)?.let { it to series.title }
    }

    fun saveProgress() {
        val duration = player.duration
        if (info?.isLive == true || duration == C.TIME_UNSET || duration <= 0) return
        val p = WatchProgress(currentId, player.currentPosition, duration, System.currentTimeMillis())
        scope.launch { container.progress.save(p) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                state.isPlaying = isPlaying
                if (isPlaying) { state.retries = 0; state.reconnecting = false }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                state.buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) state.controlsVisible = true
            }
            override fun onPlayerError(error: PlaybackException) {
                // Coupure réseau (fréquente en IPTV) : reconnexion silencieuse avant d'afficher l'erreur.
                if (PlaybackErrorMessage.isTransient(error) && state.retries < MAX_AUTO_RETRIES) {
                    state.retries++
                    state.reconnecting = true
                    state.retryTick++
                } else {
                    state.reconnecting = false
                    state.error = PlaybackErrorMessage.from(error)
                }
            }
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
        player.setMediaItem(
            Media3Item.Builder().setUri(source)
                // Les flux HLS de sources IPTV n'ont pas toujours l'extension .m3u8 en fin d'adresse.
                .apply { if (source.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }
                .build(),
        )
        if (resume && currentId == id) container.progress.get(id)?.takeIf { it.isResumable }?.let { player.seekTo(it.positionMillis) }
        player.prepare()
        player.playWhenReady = true
    }

    LaunchedEffect(state.retryTick) {
        if (state.retryTick == 0) return@LaunchedEffect
        delay(2_000L shl (state.retries - 1)) // 2 s, 4 s, 8 s
        if (isLive) player.seekToDefaultPosition() // le direct reprend au présent, pas au point de coupure
        player.prepare()
        player.play()
    }

    // Mise en veille / retour à l'accueil du téléviseur : pause et sauvegarde ; au retour, le direct
    // repart au présent, la VOD attend l'utilisateur, commandes affichées.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, isLive) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> { saveProgress(); player.pause() }
                androidx.lifecycle.Lifecycle.Event.ON_START -> if (player.playbackState != Player.STATE_IDLE || state.error != null) {
                    if (isLive) { player.seekToDefaultPosition(); player.prepare(); player.play() } else state.controlsVisible = true
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Fin d'épisode : carte « Épisode suivant » puis lecture automatique.
    LaunchedEffect(next, isLive) {
        if (next == null || isLive) return@LaunchedEffect
        while (true) {
            delay(1_000)
            val duration = player.duration
            val remaining = if (duration == C.TIME_UNSET || duration <= 0) Long.MAX_VALUE else duration - player.currentPosition
            val ended = player.playbackState == Player.STATE_ENDED
            if (!state.nextDismissed && (ended || remaining <= NEXT_EPISODE_LEAD_MS)) {
                if (state.nextSecondsLeft < 0) state.nextSecondsLeft = NEXT_EPISODE_COUNTDOWN_S
                else if (state.nextSecondsLeft > 0 && (player.isPlaying || ended)) state.nextSecondsLeft--
            }
        }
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

    fun playNext() {
        val target = next?.first ?: return
        saveProgress()
        state.nextSecondsLeft = -1
        state.nextDismissed = false
        state.error = null
        state.controlsVisible = false
        currentId = target.id
    }
    LaunchedEffect(state.nextSecondsLeft) { if (state.nextSecondsLeft == 0) playNext() }

    fun tune(channel: Channel) {
        state.channelListOpen = false
        if (channel.id == currentId) { state.bannerVisible = true; return }
        state.error = null
        currentId = channel.id
        state.bannerVisible = true
        state.lastInteraction++
    }

    val numbers = rememberNumberEntry { number ->
        when (val target = container.channelPlan.resolve(number, channels)) {
            is NumberTarget.Tune -> tune(target.channel)
            is NumberTarget.Universe -> target.firstChannel?.let(::tune)
            is NumberTarget.OpenPlatform -> onOpenPlatform(target.platform)
            NumberTarget.OpenGuide -> onOpenGuide(currentId)
            NumberTarget.Nothing -> Unit
        }
    }

    // Bandeau du direct : masqué automatiquement.
    LaunchedEffect(state.bannerVisible, state.lastInteraction, state.panelOpen) {
        if (state.bannerVisible && !state.panelOpen) {
            delay(LIVE_BANNER_MS)
            state.bannerVisible = false
        }
    }
    // Le direct n'affiche jamais la barre de progression de la VOD.
    LaunchedEffect(isLive) {
        if (isLive) {
            state.controlsVisible = false
            state.bannerVisible = true
        }
    }

    BackHandler {
        when {
            state.channelListOpen -> state.channelListOpen = false
            state.nextSecondsLeft >= 0 -> { state.nextDismissed = true; state.nextSecondsLeft = -1 }
            state.panelOpen -> state.panelOpen = false
            isLive && state.bannerVisible -> state.bannerVisible = false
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
            .onPreviewKeyEvent { event -> isLive && !state.panelOpen && !state.channelListOpen && numbers.onKey(event) }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                state.lastInteraction++
                if (isLive && event.key.nativeKeyCode == AndroidKeyEvent.KEYCODE_GUIDE) { onOpenGuide(currentId); return@onKeyEvent true }
                // Panneaux ouverts : les flèches déplacent le focus, elles ne zappent pas.
                if (state.panelOpen || state.channelListOpen || state.nextSecondsLeft >= 0) return@onKeyEvent false
                if (isLive && state.error == null) return@onKeyEvent onLiveKey(event.key.nativeKeyCode, state, channels, currentId, ::tune)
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

        if ((state.buffering || state.reconnecting) && state.error == null) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                LoadingRing(Modifier.size(44.dp))
                if (state.reconnecting) {
                    androidx.tv.material3.Text(
                        "Reconnexion à la source…", style = com.aura.tv.designsystem.AuraTheme.type.body,
                        color = AuraColors.OnSurface, modifier = Modifier.padding(top = 16.dp).testTag("reconnecting"),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = isLive && state.bannerVisible && state.error == null && !state.panelOpen,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(300)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            currentChannel?.let { LiveBanner(it, isDemo = info?.isDemo == true) }
        }

        if (isLive && state.channelListOpen && channels.isNotEmpty()) {
            ChannelListOverlay(channels, currentId, onTune = ::tune, modifier = Modifier.align(Alignment.CenterStart))
        }

        val upNext = next
        if (upNext != null && state.nextSecondsLeft >= 0 && state.error == null) {
            NextEpisodeCard(
                episode = upNext.first,
                seriesTitle = upNext.second,
                secondsLeft = state.nextSecondsLeft,
                onPlayNow = ::playNext,
                onCancel = { state.nextDismissed = true; state.nextSecondsLeft = -1 },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 48.dp, bottom = 120.dp),
            )
        }

        NumberEntryOverlay(
            state = numbers,
            preview = { container.channelPlan.preview(it, channels) },
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 27.dp, end = 48.dp),
        )

        AnimatedVisibility(
            visible = info != null && !isLive && state.controlsVisible && state.error == null,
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
                onAudioLanguage = { playerPrefs.audioLanguage = it },
                onTextLanguage = { playerPrefs.textLanguage = it },
            )
        }

        state.error?.let { message ->
            PlayerError(
                message = message,
                onRetry = {
                    state.error = null
                    state.retries = 0
                    if (isLive) player.seekToDefaultPosition()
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
    var bannerVisible by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var channelListOpen by mutableStateOf(false)
    var retries by mutableIntStateOf(0)
    var retryTick by mutableIntStateOf(0)
    var reconnecting by mutableStateOf(false)
    /** -1 : carte « Épisode suivant » masquée ; sinon secondes restantes avant la lecture automatique. */
    var nextSecondsLeft by mutableIntStateOf(-1)
    var nextDismissed by mutableStateOf(false)
}

/**
 * Messages d'erreur lisibles. On n'affiche JAMAIS le message brut de l'exception :
 * il peut contenir l'URL du flux, donc des identifiants de source (SECURITY.md §2).
 */
object PlaybackErrorMessage {
    /** Erreurs réseau passagères (coupure, délai, retard sur le direct) : reconnexion automatique. */
    fun isTransient(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
        PlaybackException.ERROR_CODE_TIMEOUT,
        -> true
        else -> false
    }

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
