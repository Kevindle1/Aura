package com.aura.tv.ui.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraWordmark
import com.aura.tv.designsystem.components.DemoBadge
import com.aura.tv.designsystem.components.LocalScrimColor
import com.aura.tv.designsystem.components.PlatformWordmark
import com.aura.tv.designsystem.components.accentColor
import com.aura.tv.designsystem.components.backgroundColor
import com.aura.tv.model.HomeContent
import com.aura.tv.model.Platform
import com.aura.tv.model.platformHome
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.EmptyState
import com.aura.tv.ui.home.HomeContentView
import com.aura.tv.ui.home.LocalOverlineColor
import com.aura.tv.ui.home.SignatureHalo
import com.aura.tv.ui.shell.TopBarHeight

/**
 * Page d'une plateforme (ou catalogue complet AURA si [platform] est nul).
 *
 * Même mise en page que l'accueil AURA ; seules la couleur de fond et la signature changent,
 * pour reconnaître la plateforme au premier coup d'œil sans imiter son interface.
 */
@Composable
fun PlatformScreen(platform: Platform?, navigator: AuraNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val content by produceState<HomeContent?>(null, platform) {
        value = platformHome(platform, catalog.movies(), catalog.series(), catalog.isDemo)
    }
    PlatformContent(platform, content ?: return, navigator)
}

@Composable
fun PlatformContent(platform: Platform?, content: HomeContent, navigator: AuraNavigator) {
    val background = platform?.backgroundColor() ?: AuraColors.Background
    Box(Modifier.fillMaxSize().background(background).testTag("platform_${platform?.id ?: "aura"}_page")) {
        if (content.sections.isEmpty()) {
            EmptyState(
                title = platform?.label ?: "Catalogue complet",
                message = if (platform == null) "Ajoutez une source pour retrouver ici tout votre catalogue."
                else "Aucun titre de votre catalogue n'est indiqué comme disponible sur ${platform.label}.",
            )
        } else {
            if (platform != null) SignatureHalo(Color(platform.signature), strength = 0.30f)
            CompositionLocalProvider(
                LocalScrimColor provides background,
                LocalOverlineColor provides (platform?.let { Color(it.signature) } ?: AuraColors.AccentBright),
            ) {
                HomeContentView(
                    content = content,
                    navigator = navigator,
                    screenKey = "platform.${platform?.id ?: "aura"}",
                    featuredOverline = if (platform == null) "Catalogue complet" else "À la une sur ${platform.label}",
                )
            }
        }
        PlatformHeader(platform, isDemo = content.isDemo)
    }
}

/** Signature en haut à gauche, à la place de la barre d'onglets de l'accueil. */
@Composable
private fun PlatformHeader(platform: Platform?, isDemo: Boolean) {
    Row(
        Modifier
            .height(TopBarHeight)
            .padding(start = AuraTvMetrics.SafeHorizontal, top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (platform == null) {
            AuraWordmark(size = 26.sp)
            Spacer(Modifier.width(14.dp))
            Text("Catalogue complet", style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
        } else {
            PlatformWordmark(platform, size = 26.sp)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.width(4.dp).height(4.dp).clip(RoundedCornerShape(50)).background(Color(platform.signature)))
            Spacer(Modifier.width(14.dp))
            Text("dans AURA", style = AuraTheme.type.label, color = Color.White.copy(alpha = 0.6f))
        }
        if (isDemo) {
            Spacer(Modifier.width(16.dp))
            DemoBadge()
        }
    }
}
