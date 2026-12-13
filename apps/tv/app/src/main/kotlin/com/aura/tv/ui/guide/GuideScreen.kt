package com.aura.tv.ui.guide

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraImage
import com.aura.tv.designsystem.components.DemoBadge
import com.aura.tv.designsystem.components.ProgressLine
import com.aura.tv.model.Channel
import com.aura.tv.model.GuideWindow
import com.aura.tv.model.MediaId
import com.aura.tv.model.NumberTarget
import com.aura.tv.model.Program
import com.aura.tv.model.currentProgram
import com.aura.tv.model.preview
import com.aura.tv.model.programAt
import com.aura.tv.model.resolve
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.common.localTime
import com.aura.tv.ui.common.tryRequestFocus
import com.aura.tv.ui.live.NumberEntryOverlay
import com.aura.tv.ui.live.rememberNumberEntry
import com.aura.tv.ui.shell.LocalNow
import kotlinx.coroutines.launch

/** Durée visible à l'écran. */
private const val WINDOW_MINUTES = 120

/** Largeur d'une minute dans la grille (2 h ≈ 660 dp). */
private const val DP_PER_MINUTE = 5.5f

private val ChannelColumn = 212.dp
private val RowHeight = 50.dp
private val RowGap = 4.dp
private val CellGap = 3.dp

private fun minutesToDp(millis: Long): Dp = (millis / GuideWindow.MINUTE.toFloat() * DP_PER_MINUTE).dp

/**
 * Guide des programmes en grille, façon décodeur : chaînes numérotées à gauche,
 * heures en haut, programmes en cases proportionnelles à leur durée, ligne « maintenant ».
 *
 * ◀ ▶ : programme précédent / suivant (la grille avance par demi-heures),
 * ▲ ▼ : chaîne précédente / suivante, 0–9 : aller à un numéro, OK : regarder la chaîne.
 */
@Composable
fun GuideScreen(initialChannel: MediaId?, navigator: AuraNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val version = com.aura.tv.ui.common.rememberCatalogVersion()
    val channels by produceState<List<Channel>?>(null, version) { value = catalog.channels().sortedBy { it.number } }
    val loaded = channels ?: run { com.aura.tv.ui.common.ChannelListSkeleton(); return }
    if (loaded.isEmpty()) {
        if (!com.aura.tv.ui.common.ImportingState()) EmptyState("Guide des programmes", "Le guide apparaîtra ici une fois une source de chaînes ajoutée dans Réglages.")
        return
    }
    GuideContent(loaded, initialChannel, catalog.isDemo, navigator)
}

@Composable
fun GuideContent(channels: List<Channel>, initialChannel: MediaId?, isDemo: Boolean, navigator: AuraNavigator) {
    val now = LocalNow.current
    val plan = LocalAppContainer.current.channelPlan
    var window by remember(channels) { mutableStateOf(GuideWindow.around(now, WINDOW_MINUTES, channels)) }
    val initial = channels.firstOrNull { it.id == initialChannel } ?: channels.first()
    var selected by remember { mutableStateOf(initial to (initial.currentProgram(now) ?: initial.programs.firstOrNull())) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (channels.indexOf(initial) - 1).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    // Demande de focus : chaîne + heure visée (le programme à cette heure prend le focus).
    var focusTarget by remember { mutableStateOf<Pair<MediaId, Long>?>(initial.id to now) }

    fun goTo(channel: Channel) {
        val at = selected.second?.let { maxOf(it.startMillis, window.startMillis) } ?: now
        scope.launch {
            listState.scrollToItem((channels.indexOf(channel) - 1).coerceAtLeast(0))
            focusTarget = channel.id to at
        }
    }

    val numbers = rememberNumberEntry { number ->
        when (val target = plan.resolve(number, channels)) {
            is NumberTarget.Tune -> goTo(target.channel)
            is NumberTarget.Universe -> target.firstChannel?.let(::goTo)
            is NumberTarget.OpenPlatform -> navigator.openPlatform(target.platform)
            NumberTarget.OpenGuide, NumberTarget.Nothing -> Unit
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(AuraColors.Background)
            .onPreviewKeyEvent { numbers.onKey(it) }
            .testTag("guide"),
    ) {
        Column(Modifier.fillMaxSize().padding(top = AuraTvMetrics.SafeVertical)) {
            GuideHeader(selected.first, selected.second, isDemo, Modifier.padding(horizontal = AuraTvMetrics.SafeHorizontal))
            Spacer(Modifier.height(14.dp))
            TimeRuler(window, Modifier.padding(start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal))
            Box(Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().testTag("guideRows"),
                    contentPadding = PaddingValues(start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal, top = 6.dp, bottom = 24.dp),
                ) {
                    itemsIndexed(channels, key = { _, c -> c.id.value }) { _, channel ->
                        GuideRow(
                            channel = channel,
                            window = window,
                            focusAt = focusTarget?.takeIf { it.first == channel.id }?.second,
                            onFocusConsumed = { focusTarget = null },
                            onFocused = { program ->
                                selected = channel to program
                                window = window.follow(program)
                            },
                            onOpen = { program ->
                                if (program.isOnAir(now)) navigator.play(channel.id, false)
                            },
                        )
                    }
                }
                NowLine(window, now)
            }
        }
        NumberEntryOverlay(
            state = numbers,
            preview = { plan.preview(it, channels) },
            modifier = Modifier.align(Alignment.TopEnd).padding(top = AuraTvMetrics.SafeVertical, end = AuraTvMetrics.SafeHorizontal),
        )
    }
}

/** Informations du programme sélectionné, au-dessus de la grille. */
@Composable
private fun GuideHeader(channel: Channel, program: Program?, isDemo: Boolean, modifier: Modifier = Modifier) {
    val now = LocalNow.current
    Row(modifier.fillMaxWidth().height(128.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("GUIDE DES PROGRAMMES", style = AuraTheme.type.overline, color = AuraColors.AccentBright)
                if (isDemo) {
                    Spacer(Modifier.width(12.dp))
                    DemoBadge()
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "${channel.number}  ·  ${channel.name.uppercase()}" +
                    (program?.let { "  ·  ${localTime(it.startMillis)} – ${localTime(it.endMillis)}" } ?: ""),
                style = AuraTheme.type.overline,
                color = AuraColors.OnSurfaceMuted,
                maxLines = 1,
            )
            Spacer(Modifier.height(4.dp))
            Text(program?.title ?: "Programme indisponible", style = AuraTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            val status = when {
                program == null -> ""
                program.isOnAir(now) -> "En cours  ·  OK pour regarder"
                program.endMillis <= now -> "Terminé"
                else -> "À venir  ·  dans ${((program.startMillis - now) / GuideWindow.MINUTE).coerceAtLeast(1)} min"
            }
            Text(
                listOf(status, program?.synopsis.orEmpty()).filter { it.isNotBlank() }.joinToString("  —  "),
                style = AuraTheme.type.label,
                color = AuraColors.OnSurfaceMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 24.dp),
            )
        }
        Box(Modifier.fillMaxHeight().aspectRatio(16f / 9f).clip(RoundedCornerShape(AuraTvMetrics.CornerRadius)).background(AuraColors.Surface)) {
            AuraImage(program?.image, program?.title, Modifier.fillMaxSize(), fallback = {})
            if (program != null && program.isOnAir(now)) {
                ProgressLine(
                    program.progress(now),
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp),
                    height = 3.dp,
                    track = AuraColors.OnSurface.copy(alpha = 0.25f),
                )
            }
        }
    }
}

/** Réglette des heures : une graduation par demi-heure. */
@Composable
private fun TimeRuler(window: GuideWindow, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(26.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Aujourd'hui", style = AuraTheme.type.label.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.width(ChannelColumn))
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            var t = window.startMillis
            while (t < window.endMillis) {
                val x = minutesToDp(t - window.startMillis)
                Row(Modifier.offset(x = x).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(1.dp).height(12.dp).background(AuraColors.OnSurface.copy(alpha = 0.3f)))
                    Spacer(Modifier.width(6.dp))
                    Text(localTime(t), style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
                }
                t += GuideWindow.SLOT
            }
        }
    }
}

/** Ligne verticale de l'heure courante, sur toute la hauteur de la grille. */
@Composable
private fun NowLine(window: GuideWindow, now: Long) {
    if (now < window.startMillis || now > window.endMillis) return
    val x = AuraTvMetrics.SafeHorizontal + ChannelColumn + minutesToDp(now - window.startMillis)
    Box(Modifier.offset(x = x - 1.dp).width(2.dp).fillMaxHeight().background(AuraColors.Error.copy(alpha = 0.55f)))
    Box(Modifier.offset(x = x - 4.dp, y = 0.dp).size(8.dp).clip(RoundedCornerShape(50)).background(AuraColors.Error))
}

@Composable
private fun GuideRow(
    channel: Channel,
    window: GuideWindow,
    focusAt: Long?,
    onFocusConsumed: () -> Unit,
    onFocused: (Program) -> Unit,
    onOpen: (Program) -> Unit,
) {
    val now = LocalNow.current
    val programs = remember(channel) { channel.programs.sortedBy { it.startMillis } }
    val requesters = remember(programs) { programs.map { FocusRequester() } }

    LaunchedEffect(focusAt) {
        val at = focusAt ?: return@LaunchedEffect
        val target = channel.programAt(at)?.let(programs::indexOf)?.takeIf { it >= 0 } ?: return@LaunchedEffect
        withFrameNanos { }
        requesters[target].tryRequestFocus()
        onFocusConsumed()
    }

    Row(Modifier.fillMaxWidth().height(RowHeight + RowGap).padding(bottom = RowGap)) {
        ChannelCell(channel, Modifier.width(ChannelColumn).fillMaxHeight())
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds().testTag("guideRow_${channel.number}")) {
            programs.forEachIndexed { index, program ->
                val start = maxOf(program.startMillis, window.startMillis - GuideWindow.SLOT * 4)
                val x = minutesToDp(start - window.startMillis)
                val width = minutesToDp(program.endMillis - start) - CellGap
                ProgramCell(
                    program = program,
                    now = now,
                    // Le titre d'un programme commencé avant la fenêtre reste lisible au bord gauche.
                    textInset = if (x < 0.dp) -x else 0.dp,
                    onFocused = { onFocused(program) },
                    onClick = { onOpen(program) },
                    modifier = Modifier
                        .offset(x = x)
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .width(width.coerceAtLeast(8.dp))
                        .fillMaxHeight()
                        .focusRequester(requesters[index])
                        .onKeyEvent { event ->
                            // ◀ ▶ restent dans la rangée, même vers une case hors de l'écran.
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (event.key.nativeKeyCode) {
                                AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    requesters.getOrNull(index + 1)?.tryRequestFocus()
                                    true
                                }
                                AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                                    requesters.getOrNull(index - 1)?.tryRequestFocus()
                                    true
                                }
                                else -> false
                            }
                        }
                        .testTag("program_${channel.number}_$index"),
                )
            }
        }
    }
}

@Composable
private fun ChannelCell(channel: Channel, modifier: Modifier = Modifier) {
    Row(modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            channel.number.toString(),
            style = AuraTheme.type.label.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            channel.name,
            style = AuraTheme.type.label,
            color = AuraColors.OnSurface.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProgramCell(
    program: Program,
    now: Long,
    textInset: Dp,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onAir = program.isOnAir(now)
    val past = program.endMillis <= now
    Surface(
        onClick = onClick,
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocused() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(5.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when {
                onAir -> AuraColors.SurfaceRaised
                past -> AuraColors.Surface.copy(alpha = 0.6f)
                else -> AuraColors.Surface
            },
            contentColor = if (past) AuraColors.OnSurfaceMuted else AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Column(
            Modifier.fillMaxSize().padding(start = textInset + 10.dp, end = 8.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                program.title,
                style = AuraTheme.type.label.copy(fontWeight = FontWeight.SemiBold),
                color = LocalContentColor.current,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${localTime(program.startMillis)} – ${localTime(program.endMillis)}",
                style = AuraTheme.type.label.copy(fontSize = 13.sp),
                color = LocalContentColor.current.copy(alpha = 0.7f),
                maxLines = 1,
            )
        }
        if (onAir) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                ProgressLine(program.progress(now), Modifier.fillMaxWidth(), height = 2.dp, track = LocalContentColor.current.copy(alpha = 0f))
            }
        }
    }
}
