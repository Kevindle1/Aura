package com.aura.tv.ui.intro

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.ui.common.tryRequestFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.exp

/**
 * Ouverture d'AURA (≈ 2,6 s), calée sur le son ([IntroCues]) :
 *  - coup feutré : un trait de lumière s'allume au centre ;
 *  - l'accord s'ouvre : le halo grandit, les lettres A U R A se resserrent ;
 *  - sommet : un reflet traverse le logo ;
 *  - 2,1 s : fondu vers l'application.
 * Une touche de la télécommande passe l'ouverture.
 */
@Composable
fun IntroScreen(sound: IntroSound, onFinished: () -> Unit, playSound: Boolean = true) {
    val context = LocalContext.current
    val clock = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    var done = remember { booleanArrayOf(false) }
    val finish = {
        if (!done[0]) {
            done[0] = true
            IntroPlayer.stop()
            onFinished()
        }
    }
    LaunchedEffect(Unit) {
        focus.tryRequestFocus()
        if (playSound) IntroPlayer.play(context, sound)
        launch { clock.animateTo(TOTAL_MS.toFloat(), tween(TOTAL_MS, easing = LinearEasing)) }
        delay(TOTAL_MS.toLong())
        finish()
    }
    BackHandler { finish() }

    val ms = clock.value
    val cues = sound.cues
    fun stage(start: Int, dur: Int) = FastOutSlowInEasing.transform(((ms - start) / dur).coerceIn(0f, 1f))
    val fadeOut = 1f - stage(2_100, 500)

    Box(
        Modifier.fillMaxSize().background(AuraColors.Background)
            .focusRequester(focus).focusable()
            .onPreviewKeyEvent { if (it.type == KeyEventType.KeyDown) { finish(); true } else false }
            .testTag("intro"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = fadeOut }) {
            val w = size.width
            val h = size.height
            val c = Offset(w / 2, h / 2)
            // « ta » : petit éclat, puis « daaam » : halo qui s'ouvre et respire.
            val tick = stage(cues.tick, 160) * exp(-((ms - cues.tick).coerceAtLeast(0f)) / 260f)
            val bloom = stage(cues.bloom, 900)
            val pulse = 1f + 0.04f * kotlin.math.sin(ms / 70f) * (1f - stage(cues.sheen - 300, 300))
            drawCircle(
                Brush.radialGradient(
                    0f to AuraColors.Accent.copy(alpha = 0.85f * bloom),
                    0.45f to AuraColors.Accent.copy(alpha = 0.30f * bloom),
                    1f to Color.Transparent,
                    center = c, radius = w * 0.55f * (0.35f + 0.65f * bloom) * pulse,
                ),
                radius = w * 0.55f * (0.35f + 0.65f * bloom) * pulse, center = c,
            )
            drawCircle(
                Brush.radialGradient(
                    0f to AuraColors.AccentBright.copy(alpha = 0.45f * (tick + 0.4f * bloom)),
                    1f to Color.Transparent,
                    center = c, radius = w * 0.18f,
                ),
                radius = w * 0.18f, center = c,
            )
            // Trait de lumière horizontal qui s'étire depuis le centre.
            val line = stage(cues.tick, 700)
            val half = w * 0.36f * line
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.5f to AuraColors.OnSurface.copy(alpha = 0.55f * (1f - 0.6f * bloom)),
                    1f to Color.Transparent,
                    startX = c.x - half, endX = c.x + half,
                ),
                topLeft = Offset(c.x - half, c.y + h * 0.11f), size = androidx.compose.ui.geometry.Size(half * 2, 2.dp.toPx()),
            )
            drawRect(Brush.radialGradient(0.55f to Color.Transparent, 1f to AuraColors.Background, center = c, radius = w * 0.75f))
        }
        Wordmark(ms, fadeOut, cues)
    }
}

@Composable
private fun Wordmark(ms: Float, fadeOut: Float, cues: IntroCues) {
    fun stage(start: Int, dur: Int) = FastOutSlowInEasing.transform(((ms - start) / dur).coerceIn(0f, 1f))
    val sweep = -0.3f + 1.6f * stage(cues.sheen, 650)
    val widthPx = with(LocalDensity.current) { 560.dp.toPx() }
    val sheen = Brush.linearGradient(
        0f to AuraColors.OnSurface.copy(alpha = 0.86f),
        (sweep - 0.14f).coerceIn(0f, 1f) to AuraColors.OnSurface.copy(alpha = 0.86f),
        sweep.coerceIn(0f, 1f) to Color.White,
        (sweep + 0.14f).coerceIn(0f, 1f) to AuraColors.OnSurface.copy(alpha = 0.86f),
        1f to AuraColors.OnSurface.copy(alpha = 0.86f),
        start = Offset(0f, 0f), end = Offset(widthPx, widthPx * 0.2f),
    )
    val spacing = 0.06f + 0.5f * (1f - stage(cues.bloom - 40, 1_100))
    val style = AuraTheme.type.display.copy(
        fontSize = 150.sp, lineHeight = 160.sp, letterSpacing = spacing.em, fontWeight = FontWeight.Normal, brush = sheen,
    )
    val rise = with(LocalDensity.current) { 40.dp.toPx() }
    Row(Modifier.graphicsLayer { alpha = fadeOut; val s = 1f + 0.03f * stage(cues.sheen, 400); scaleX = s; scaleY = s }.testTag("introWordmark")) {
        "AURA".forEachIndexed { i, ch ->
            val p = stage(120 + i * 120, 760)
            Text(
                ch.toString(),
                style = style,
                modifier = Modifier.graphicsLayer {
                    alpha = p
                    translationY = (1f - p) * rise
                    val s = 1.18f - 0.18f * p
                    scaleX = s; scaleY = s
                },
            )
        }
    }
}

private const val TOTAL_MS = 2_600
