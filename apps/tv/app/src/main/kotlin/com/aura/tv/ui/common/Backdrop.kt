package com.aura.tv.ui.common

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import com.aura.tv.designsystem.AuraMotion
import com.aura.tv.designsystem.components.AuraImage
import com.aura.tv.designsystem.components.BackdropScrims
import com.aura.tv.model.ImageRef
import kotlinx.coroutines.delay

/**
 * Arrière-plan plein écran. Changement retardé ([AuraMotion.BackdropDebounceMillis]) puis fondu enchaîné :
 * pas de scintillement quand l'utilisateur fait défiler rapidement.
 */
@Composable
fun ImmersiveBackdrop(image: ImageRef?, modifier: Modifier = Modifier, debounce: Boolean = true) {
    var shown by remember { mutableStateOf(image) }
    LaunchedEffect(image) {
        if (debounce && shown != null) delay(AuraMotion.BackdropDebounceMillis.toLong())
        shown = image
    }
    Box(modifier.fillMaxSize()) {
        Crossfade(shown, animationSpec = tween(AuraMotion.BackdropCrossfadeMillis), label = "backdrop") { ref ->
            AuraImage(ref, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopEnd,
                fallback = { com.aura.tv.designsystem.components.AmbientBackdrop() })
        }
        BackdropScrims()
    }
}
