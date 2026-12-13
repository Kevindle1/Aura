package com.aura.tv.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraSans
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.DemoBadge
import com.aura.tv.designsystem.components.ProgressLine
import com.aura.tv.model.Channel
import com.aura.tv.model.currentProgram
import com.aura.tv.model.nextProgram
import com.aura.tv.ui.common.localTime
import com.aura.tv.ui.shell.LocalNow

/**
 * Bandeau du direct, affiché à chaque changement de chaîne : numéro, chaîne,
 * programme en cours avec sa progression, programme suivant et rappel des touches.
 */
@Composable
fun LiveBanner(channel: Channel, isDemo: Boolean, modifier: Modifier = Modifier) {
    val now = LocalNow.current
    val current = channel.currentProgram(now)
    val next = channel.nextProgram(now)
    Box(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to AuraColors.Scrim.copy(alpha = 0f), 0.35f to AuraColors.Scrim.copy(alpha = 0.82f), 1f to AuraColors.Scrim.copy(alpha = 0.96f)))
            .padding(start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal, top = 64.dp, bottom = AuraTvMetrics.SafeVertical + 4.dp)
            .testTag("liveBanner"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Numéro façon décodeur : grand, à chasse fixe.
            Text(
                channel.number.toString(),
                style = AuraTheme.type.display.copy(fontFamily = AuraSans, fontWeight = FontWeight.SemiBold, fontSize = 52.sp, fontFeatureSettings = "tnum"),
                color = AuraColors.OnSurface,
            )
            Spacer(Modifier.width(22.dp))
            Box(Modifier.width(1.dp).height(84.dp).background(AuraColors.OnSurface.copy(alpha = 0.2f)))
            Spacer(Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.name.uppercase(), style = AuraTheme.type.overline, color = AuraColors.OnSurface.copy(alpha = 0.85f))
                    Spacer(Modifier.width(10.dp))
                    LiveDot()
                    Spacer(Modifier.width(6.dp))
                    Text("EN DIRECT", style = AuraTheme.type.overline, color = AuraColors.OnSurfaceMuted)
                    if (isDemo) {
                        Spacer(Modifier.width(12.dp))
                        DemoBadge()
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    current?.title ?: "Programme indisponible",
                    style = AuraTheme.type.headline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (current != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(localTime(current.startMillis), style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
                        ProgressLine(current.progress(now), Modifier.weight(1f), height = 3.dp, track = AuraColors.OnSurface.copy(alpha = 0.18f))
                        Text(localTime(current.endMillis), style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (next != null) {
                        Text("À SUIVRE", style = AuraTheme.type.overline, color = AuraColors.AccentBright)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${localTime(next.startMillis)}  ${next.title}",
                            style = AuraTheme.type.label,
                            color = AuraColors.OnSurface.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        "▲▼ zapper   ·   ◀ chaînes   ·   0–9 numéro   ·   Guide : grille   ·   OK audio",
                        style = AuraTheme.type.label,
                        color = AuraColors.OnSurfaceMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveDot() {
    Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(AuraColors.Error))
}
