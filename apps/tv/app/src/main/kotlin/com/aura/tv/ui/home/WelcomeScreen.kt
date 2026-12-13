package com.aura.tv.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Durée de la mise en scène d'ouverture (logo, textes, panneaux), en millisecondes. */
private const val INTRO_MILLIS = 2200

/**
 * Écran d'accueil tant qu'aucune source n'est ajoutée (variante prod) : aucune affiche ni
 * titre inventés — l'effet vient du mouvement, de la lumière et de la typographie.
 *
 * Mise en scène : fond « aurore » animé, logo révélé lettre à lettre avec reflet, panneaux
 * flottants en perspective (Direct, Guide, Films et séries) dessinés en formes abstraites,
 * bouton principal avec halo.
 */
@Composable
fun WelcomeScreen(onAddSource: () -> Unit, modifier: Modifier = Modifier) {
    val intro = remember { Animatable(0f) }
    LaunchedEffect(Unit) { intro.animateTo(1f, tween(INTRO_MILLIS, easing = LinearEasing)) }
    val t = intro.value

    /** Avancement local (0→1, adouci) d'un élément qui entre à [startMs] pendant [durMs]. */
    fun stage(startMs: Int, durMs: Int = 700): Float {
        val raw = ((t * INTRO_MILLIS - startMs) / durMs).coerceIn(0f, 1f)
        return FastOutSlowInEasing.transform(raw)
    }

    Box(modifier.fillMaxSize().background(AuraColors.Background).testTag("welcome")) {
        AuroraBackground(Modifier.fillMaxSize().graphicsLayer { alpha = stage(0, 1200) })

        FeaturePanels(stage = ::stage, modifier = Modifier.align(Alignment.CenterEnd))

        Column(
            Modifier
                .align(Alignment.CenterStart)
                .padding(start = AuraTvMetrics.SafeHorizontal, top = 56.dp)
                .widthIn(max = 520.dp),
        ) {
            Reveal(stage(150)) {
                Text("BIENVENUE", style = AuraTheme.type.overline, color = AuraColors.AccentBright)
            }
            AuraWordmark(stage = ::stage)
            Reveal(stage(950)) {
                Text(
                    "Vos chaînes, vos films, vos séries.\nUn seul écran.",
                    style = AuraTheme.type.headline,
                    color = AuraColors.OnSurface,
                )
            }
            Spacer(Modifier.height(14.dp))
            Reveal(stage(1100)) {
                Text(
                    "Ajoutez votre source : AURA réunit tout, numérote vos chaînes comme sur votre box " +
                        "et reprend là où vous vous êtes arrêté.",
                    style = AuraTheme.type.body,
                    color = AuraColors.OnSurfaceMuted,
                )
            }
            Spacer(Modifier.height(26.dp))
            Reveal(stage(1300)) { WelcomeAction(onAddSource) }
            Spacer(Modifier.height(30.dp))
            CompatibleSources(alpha = stage(1600))
        }
    }
}

/** Fait monter et apparaître un élément selon son avancement [p]. */
@Composable
private fun Reveal(p: Float, content: @Composable () -> Unit) {
    val rise = with(LocalDensity.current) { 18.dp.toPx() }
    Box(Modifier.graphicsLayer { alpha = p; translationY = (1f - p) * rise }) { content() }
}

/** « AURA » : lettres révélées une à une, puis reflet de lumière qui traverse le mot en boucle. */
@Composable
private fun AuraWordmark(stage: (Int, Int) -> Float) {
    val sweep by rememberInfiniteTransition(label = "sheen").animateFloat(
        initialValue = -0.6f, targetValue = 1.6f,
        animationSpec = infiniteRepeatable(tween(5200, delayMillis = 1800, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "sweep",
    )
    val base = AuraTheme.type.display
    val style = base.copy(fontSize = 96.sp, lineHeight = 104.sp, letterSpacing = 0.06.em, fontWeight = FontWeight.Normal)
    val widthPx = with(LocalDensity.current) { 340.dp.toPx() }
    val sheen = Brush.linearGradient(
        0f to AuraColors.OnSurface.copy(alpha = 0.82f),
        (sweep - 0.12f).coerceIn(0f, 1f) to AuraColors.OnSurface.copy(alpha = 0.82f),
        sweep.coerceIn(0f, 1f) to AuraColors.OnSurface,
        (sweep + 0.12f).coerceIn(0f, 1f) to AuraColors.OnSurface.copy(alpha = 0.82f),
        1f to AuraColors.OnSurface.copy(alpha = 0.82f),
        start = Offset(0f, 0f), end = Offset(widthPx, widthPx * 0.25f),
    )
    val rise = with(LocalDensity.current) { 28.dp.toPx() }
    Row(Modifier.padding(top = 2.dp, bottom = 6.dp).testTag("wordmark")) {
        "AURA".forEachIndexed { i, ch ->
            val p = stage(350 + i * 110, 800)
            Text(
                ch.toString(),
                style = style.copy(brush = sheen),
                modifier = Modifier.graphicsLayer {
                    alpha = p
                    translationY = (1f - p) * rise
                    val s = 0.92f + 0.08f * p
                    scaleX = s; scaleY = s
                },
            )
        }
    }
}

/** Bouton principal, avec un halo qui « respire » lorsqu'il a le focus. */
@Composable
private fun WelcomeAction(onAddSource: () -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    val glow by animateFloatAsState(if (focused) 1f else 0f, tween(400), label = "glow")
    val breath by rememberInfiniteTransition(label = "breath").animateFloat(
        0.55f, 1f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box {
            // Halo vert derrière le bouton (dessiné hors de ses bords).
            Canvas(Modifier.matchParentSize()) {
                val a = glow * breath
                if (a > 0f) {
                    val r = size.height * 1.6f
                    scale(scaleX = size.width * 0.9f / r, scaleY = 1f, pivot = center) {
                        drawCircle(
                            Brush.radialGradient(
                                0f to AuraColors.AccentBright.copy(alpha = 0.6f * a),
                                0.55f to AuraColors.AccentBright.copy(alpha = 0.18f * a),
                                1f to Color.Transparent,
                                center = center, radius = r,
                            ),
                            radius = r, center = center,
                        )
                    }
                }
            }
            AuraButton(
                "Ajouter une source",
                onClick = onAddSource,
                icon = AuraIcons.Plus,
                modifier = Modifier
                    .focusRequester(focus)
                    .onFocusChanged { focused = it.isFocused }
                    .testTag("emptyAction"),
            )
        }
        Spacer(Modifier.width(22.dp))
        Text(
            "Environ une minute.\nIdentifiants chiffrés sur ce téléviseur.",
            style = AuraTheme.type.label,
            color = AuraColors.OnSurfaceMuted,
        )
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

@Composable
private fun CompatibleSources(alpha: Float, modifier: Modifier = Modifier) {
    Row(
        modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { this.alpha = alpha },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("COMPATIBLE AVEC", style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted)
        Spacer(Modifier.width(6.dp))
        listOf("M3U", "Xtream Codes", "Jellyfin", "Emby").forEach { name ->
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, AuraColors.OnSurface.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .background(AuraColors.Surface.copy(alpha = 0.6f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(name, style = AuraTheme.type.label, color = AuraColors.OnSurface)
            }
        }
    }
}

// ——— Fond « aurore » ————————————————————————————————————————————————

/**
 * Halos verts qui dérivent lentement (trajectoires de Lissajous, 26 à 40 s), voile de
 * lumière diagonal et vignette. Tout est dessiné en dégradés : léger pour le GPU d'un téléviseur.
 */
@Composable
internal fun AuroraBackground(modifier: Modifier = Modifier) {
    val clock by rememberInfiniteTransition(label = "aurora").animateFloat(
        0f, 1f, infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val a = (clock * 2 * PI).toFloat()
        orb(Offset(w * (0.70f + 0.10f * sin(a)), h * (0.30f + 0.12f * cos(a * 1.5f))), w * 0.55f, AuraColors.Accent, 0.85f)
        orb(Offset(w * (0.92f + 0.06f * cos(a * 2f)), h * (0.85f + 0.08f * sin(a))), w * 0.42f, AuraColors.AccentBright, 0.35f)
        orb(Offset(w * (0.30f + 0.12f * cos(a)), h * (1.05f + 0.06f * sin(a * 2f))), w * 0.45f, AuraColors.Accent, 0.55f)
        orb(Offset(w * (0.55f + 0.08f * sin(a * 3f)), h * (0.10f + 0.05f * cos(a * 2f))), w * 0.30f, AuraColors.OnSurface, 0.05f)
        // Voile de lumière diagonal, très léger, qui glisse avec le temps.
        val shift = w * 0.25f * sin(a)
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent,
                0.48f to AuraColors.AccentBright.copy(alpha = 0.07f),
                0.52f to AuraColors.OnSurface.copy(alpha = 0.04f),
                0.58f to Color.Transparent,
                start = Offset(w * 0.2f + shift, 0f), end = Offset(w * 0.9f + shift, h),
            ),
        )
        // Lisibilité : le texte (à gauche) reste sur un fond profond.
        drawRect(
            Brush.horizontalGradient(
                0f to AuraColors.Background.copy(alpha = 0.92f),
                0.42f to AuraColors.Background.copy(alpha = 0.55f),
                0.7f to Color.Transparent,
            ),
        )
        drawRect(Brush.verticalGradient(0.7f to Color.Transparent, 1f to AuraColors.Background.copy(alpha = 0.8f)))
    }
}

private fun DrawScope.orb(center: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(
        Brush.radialGradient(
            0f to color.copy(alpha = alpha),
            0.45f to color.copy(alpha = alpha * 0.45f),
            1f to Color.Transparent,
            center = center, radius = radius,
        ),
        radius = radius, center = center,
    )
}

// ——— Panneaux flottants ——————————————————————————————————————————————

private data class Panel(val title: String, val x: Int, val y: Int, val rot: Float, val start: Int, val phase: Float)

private val Panels = listOf(
    Panel("Direct", x = 40, y = -122, rot = -16f, start = 600, phase = 0f),
    Panel("Guide des programmes", x = 0, y = 14, rot = -12f, start = 780, phase = 2.1f),
    Panel("Films et séries", x = 60, y = 150, rot = -18f, start = 960, phase = 4.2f),
)

/**
 * Trois panneaux en perspective, qui flottent doucement. Leurs « contenus » sont des formes
 * abstraites (barres, grille, rectangles) : aucune chaîne, aucun titre inventé.
 */
@Composable
private fun FeaturePanels(stage: (Int, Int) -> Float, modifier: Modifier = Modifier) {
    val float by rememberInfiniteTransition(label = "float").animateFloat(
        0f, (2 * PI).toFloat(), infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "f",
    )
    val density = LocalDensity.current
    Box(modifier.fillMaxHeight().width(470.dp).padding(end = 40.dp, top = 40.dp), contentAlignment = Alignment.Center) {
        Panels.forEach { panel ->
            val p = stage(panel.start, 900)
            val bob = with(density) { 6.dp.toPx() } * sin(float + panel.phase)
            val enter = with(density) { 120.dp.toPx() } * (1f - p)
            Box(
                Modifier
                    .offset(x = panel.x.dp, y = panel.y.dp)
                    .graphicsLayer {
                        alpha = p
                        translationX = enter
                        translationY = bob
                        rotationY = panel.rot + 6f * (1f - p)
                        rotationX = 3f
                        cameraDistance = 14f * density.density
                    },
            ) {
                FeaturePanel(panel.title) {
                    when (panel.title) {
                        "Direct" -> drawLiveSketch(float + panel.phase)
                        "Guide des programmes" -> drawGuideSketch(float)
                        else -> drawPostersSketch(float + panel.phase)
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.FeaturePanel(title: String, sketch: DrawScope.() -> Unit) {
    Column(
        Modifier
            .size(width = 300.dp, height = 136.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(listOf(AuraColors.SurfaceRaised.copy(alpha = 0.92f), AuraColors.Surface.copy(alpha = 0.92f))),
            )
            .border(1.dp, AuraColors.OnSurface.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
            .padding(16.dp),
    ) {
        Text(title, style = AuraTheme.type.title, color = AuraColors.OnSurface)
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().weight(1f)) { sketch() }
    }
}

/** Direct : trois lignes « numéro + barre de programme », la ligne active surlignée. */
private fun DrawScope.drawLiveSketch(t: Float) {
    val rowH = size.height / 3f
    val active = ((sin(t * 0.5f) + 1f) * 1.5f).toInt().coerceIn(0, 2)
    repeat(3) { i ->
        val y = i * rowH + rowH * 0.18f
        val h = rowH * 0.64f
        val on = i == active
        if (on) drawRoundRect(AuraColors.OnSurface.copy(alpha = 0.10f), Offset(0f, y - 2f), Size(size.width, h + 4f), CornerRadius(8f))
        drawRoundRect(if (on) AuraColors.AccentBright else AuraColors.OnSurface.copy(alpha = 0.25f), Offset(8f, y + h * 0.2f), Size(h * 0.6f, h * 0.6f), CornerRadius(6f))
        drawRoundRect(AuraColors.OnSurface.copy(alpha = if (on) 0.55f else 0.22f), Offset(h * 1.1f, y + h * 0.18f), Size(size.width * 0.42f, h * 0.26f), CornerRadius(6f))
        drawRoundRect(AuraColors.OnSurface.copy(alpha = 0.12f), Offset(h * 1.1f, y + h * 0.62f), Size(size.width * 0.62f, h * 0.16f), CornerRadius(6f))
        drawRoundRect(AuraColors.AccentBright.copy(alpha = if (on) 0.9f else 0.4f), Offset(h * 1.1f, y + h * 0.62f), Size(size.width * 0.62f * (0.3f + 0.2f * i), h * 0.16f), CornerRadius(6f))
    }
}

/** Guide : grille de programmes et ligne « maintenant » qui avance doucement. */
private fun DrawScope.drawGuideSketch(t: Float) {
    val rows = 3
    val rowH = size.height / rows
    val widths = listOf(listOf(0.35f, 0.4f, 0.25f), listOf(0.2f, 0.45f, 0.35f), listOf(0.5f, 0.3f, 0.2f))
    repeat(rows) { r ->
        var x = 0f
        widths[r].forEachIndexed { c, fw ->
            val w = size.width * fw
            drawRoundRect(
                AuraColors.OnSurface.copy(alpha = if (c == 0) 0.20f else 0.10f),
                Offset(x + 2f, r * rowH + 3f), Size(w - 4f, rowH - 6f), CornerRadius(8f),
            )
            x += w
        }
    }
    val now = size.width * (0.3f + 0.06f * sin(t))
    drawLine(AuraColors.AccentBright, Offset(now, 0f), Offset(now, size.height), strokeWidth = 3f)
    drawCircle(AuraColors.AccentBright, 5f, Offset(now, 0f))
}

/** Films et séries : rangée d'affiches abstraites, l'une « focalisée » (plus grande, claire). */
private fun DrawScope.drawPostersSketch(t: Float) {
    val n = 5
    val gap = 10f
    val w = (size.width - gap * (n - 1)) / n
    val focused = ((sin(t * 0.4f) + 1f) * 2f).toInt().coerceIn(0, n - 1)
    repeat(n) { i ->
        val on = i == focused
        val grow = if (on) 6f else 0f
        val left = i * (w + gap) - grow / 2
        drawRoundRect(
            Brush.verticalGradient(
                listOf(
                    if (on) AuraColors.AccentBright else AuraColors.Accent.copy(alpha = 0.7f + 0.06f * i),
                    AuraColors.SurfaceRaised,
                ),
                startY = 0f, endY = size.height,
            ),
            Offset(left, -grow / 2), Size(w + grow, size.height + grow), CornerRadius(8f),
        )
        if (on) drawRoundRect(AuraColors.OnSurface, Offset(left, -grow / 2), Size(w + grow, size.height + grow), CornerRadius(8f), style = androidx.compose.ui.graphics.drawscope.Stroke(3f))
    }
}
