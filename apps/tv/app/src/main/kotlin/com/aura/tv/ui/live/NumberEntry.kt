package com.aura.tv.ui.live

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraSans
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.model.ChannelNumberInput
import kotlinx.coroutines.delay

/** Délai sans nouvelle touche avant de valider le numéro tapé (comme sur un décodeur). */
const val NUMBER_COMMIT_DELAY_MS = 1_500L

/** Saisie directe d'un numéro de chaîne avec les touches 0–9 de la télécommande. */
class NumberEntryState {
    var input by mutableStateOf(ChannelNumberInput())
        internal set
    internal var commitNow by mutableStateOf(0)

    /** À appeler depuis un gestionnaire de touches ; renvoie vrai si la touche a été consommée. */
    fun onKey(event: KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val digit = digitOf(event.key.nativeKeyCode)
        if (digit != null) {
            input = input.push(digit)
            return true
        }
        if (!input.isEmpty) {
            when (event.key.nativeKeyCode) {
                AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    commitNow++
                    return true
                }
                AndroidKeyEvent.KEYCODE_BACK, AndroidKeyEvent.KEYCODE_DEL -> {
                    input = ChannelNumberInput()
                    return true
                }
            }
        }
        return false
    }

    fun clear() { input = ChannelNumberInput() }

    companion object {
        fun digitOf(keyCode: Int): Int? = when (keyCode) {
            in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> keyCode - AndroidKeyEvent.KEYCODE_0
            in AndroidKeyEvent.KEYCODE_NUMPAD_0..AndroidKeyEvent.KEYCODE_NUMPAD_9 -> keyCode - AndroidKeyEvent.KEYCODE_NUMPAD_0
            else -> null
        }
    }
}

@Composable
fun rememberNumberEntry(onCommit: (Int) -> Unit): NumberEntryState {
    val state = remember { NumberEntryState() }
    val commit by rememberUpdatedState(onCommit)
    LaunchedEffect(state.input, state.commitNow) {
        val number = state.input.number ?: run {
            if (!state.input.isEmpty) { delay(NUMBER_COMMIT_DELAY_MS); state.clear() }
            return@LaunchedEffect
        }
        if (state.commitNow == 0) delay(NUMBER_COMMIT_DELAY_MS)
        state.clear()
        state.commitNow = 0
        commit(number)
    }
    return state
}

/** Numéro en cours de saisie, en haut à droite, avec le nom de la chaîne correspondante. */
@Composable
fun NumberEntryOverlay(state: NumberEntryState, preview: (Int) -> String?, modifier: Modifier = Modifier) {
    val digits = state.input.digits
    AnimatedVisibility(digits.isNotEmpty(), modifier, enter = fadeIn(tween(90)), exit = fadeOut(tween(200))) {
        Column(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(AuraColors.Background.copy(alpha = 0.88f))
                .padding(horizontal = 22.dp, vertical = 12.dp)
                .widthIn(min = 120.dp, max = 280.dp)
                .testTag("numberEntry"),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                digits.padEnd(maxOf(digits.length, 1), '-'),
                style = AuraTheme.type.display.copy(fontFamily = AuraSans, fontSize = 44.sp, letterSpacing = 2.sp),
                color = AuraColors.OnSurface,
            )
            val name = state.input.number?.let(preview)
            Text(
                name ?: " ",
                style = AuraTheme.type.label,
                color = AuraColors.OnSurfaceMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
