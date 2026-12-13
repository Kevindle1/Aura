package com.aura.tv.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp

/**
 * Défilement « à pivot » : l'élément focalisé est amené à une position fixe ([pivotPx] depuis le bord),
 * comme sur les interfaces TV de référence. Le focus reste ainsi toujours au même endroit à l'écran.
 */
@OptIn(ExperimentalFoundationApi::class)
class PivotBringIntoViewSpec(private val pivotPx: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float = offset - pivotPx
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberPivotSpec(pivot: Dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { pivot.toPx() }
    return remember(px) { PivotBringIntoViewSpec(px) }
}

/**
 * Focus d'entrée d'un écran :
 *  - au retour d'une fiche, le focus revient sur le dernier élément focalisé ;
 *  - sinon, il va sur l'élément par défaut ([default]) ;
 *  - [allowGrab] = false quand l'utilisateur parcourt la barre d'onglets (on ne lui vole pas le focus).
 */
class EntryFocus internal constructor(private val lastKey: MutableState<String?>) {
    val default = FocusRequester()
    private val restore = FocusRequester()

    /** À appliquer à chaque élément focalisable dont on veut pouvoir restaurer le focus. */
    fun Modifier.remembered(key: String): Modifier =
        (if (key == lastKey.value) focusRequester(restore) else this)
            .onFocusChanged { if (it.hasFocus) lastKey.value = key }

    internal fun grab() {
        if (lastKey.value != null && restore.tryRequestFocus()) return
        default.tryRequestFocus()
    }
}

@Composable
fun rememberEntryFocus(screenKey: String, allowGrab: Boolean): EntryFocus {
    val last = rememberSaveable(screenKey) { mutableStateOf<String?>(null) }
    val focus = remember(screenKey) { EntryFocus(last) }
    LaunchedEffect(screenKey) {
        if (allowGrab) {
            withFrameNanos { } // laisse les listes paresseuses composer leurs éléments
            focus.grab()
        }
    }
    return focus
}

/** Demande le focus sans planter si l'élément n'est pas (encore) composé. */
fun FocusRequester.tryRequestFocus(): Boolean = runCatching { requestFocus() }.getOrDefault(false)
