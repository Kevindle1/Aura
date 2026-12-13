package com.aura.tv.ui.settings

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.sources.Parental
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Étapes de saisie du code parental. */
private enum class PinStep(val prompt: String) {
    CREATE("Choisissez un code à 4 chiffres"),
    CREATE_CONFIRM("Saisissez le code une seconde fois"),
    UNLOCK("Code parental"),
    CHANGE_CURRENT("Code actuel"),
    CHANGE_NEW("Nouveau code à 4 chiffres"),
    CHANGE_CONFIRM("Saisissez le nouveau code une seconde fois"),
}

/**
 * Réglages > Contrôle parental. Les contenus adultes (catégories « XXX », « Adultes », « +18 »…,
 * drapeaux des serveurs) sont masqués par défaut ; un code à 4 chiffres permet de les afficher
 * jusqu'au prochain redémarrage de l'application.
 */
@Composable
fun ParentalSection(parental: Parental, buttonModifier: (String) -> Modifier, showTitle: Boolean = true) {
    val hasPin by parental.hasPin.collectAsState()
    val unlocked by parental.unlocked.collectAsState()
    var step by remember { mutableStateOf<PinStep?>(null) }
    var first by remember { mutableStateOf("") }   // code saisi à l'étape précédente
    var current by remember { mutableStateOf("") } // ancien code (changement)
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun close(info: String?) { step = null; first = ""; current = ""; message = info }

    // Empreinte PBKDF2 : quelques centaines de millisecondes sur un téléviseur, hors du fil principal.
    fun submit(pin: String) {
        when (step) {
            PinStep.CREATE -> { first = pin; step = PinStep.CREATE_CONFIRM; message = null }
            PinStep.CHANGE_CURRENT -> { current = pin; step = PinStep.CHANGE_NEW; message = null }
            PinStep.CHANGE_NEW -> { first = pin; step = PinStep.CHANGE_CONFIRM; message = null }
            PinStep.CREATE_CONFIRM, PinStep.CHANGE_CONFIRM -> {
                if (pin != first) { first = ""; step = if (step == PinStep.CREATE_CONFIRM) PinStep.CREATE else PinStep.CHANGE_NEW; message = "Les deux codes sont différents. Recommencez."; return }
                val old = current.takeIf { step == PinStep.CHANGE_CONFIRM }
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.Default) { parental.setPin(pin, old) }
                    busy = false
                    when (r) {
                        Parental.Result.OK -> close(if (old == null) "Code créé." else "Code modifié.")
                        Parental.Result.WRONG -> { close(null); message = "Code actuel incorrect." }
                        Parental.Result.LOCKED_OUT -> { close(null); message = lockedMessage(parental) }
                        Parental.Result.INVALID -> message = "Le code doit comporter 4 chiffres."
                    }
                }
            }
            PinStep.UNLOCK -> {
                busy = true
                scope.launch {
                    val r = withContext(Dispatchers.Default) { parental.unlock(pin) }
                    busy = false
                    when (r) {
                        Parental.Result.OK -> close(null) // la ligne d'état l'indique déjà
                        Parental.Result.WRONG -> message = "Code incorrect."
                        Parental.Result.LOCKED_OUT -> { close(null); message = lockedMessage(parental) }
                        Parental.Result.INVALID -> message = "Le code doit comporter 4 chiffres."
                    }
                }
            }
            null -> Unit
        }
    }

    Column(Modifier.fillMaxWidth().padding(top = if (showTitle) 18.dp else 0.dp).testTag("parental")) {
        if (showTitle) Text("Contrôle parental", style = AuraTheme.type.headline)
        Text(
            when {
                unlocked -> "Contenus adultes visibles jusqu'au redémarrage d'AURA."
                hasPin -> "Contenus adultes masqués. Saisissez le code pour les afficher."
                else -> "Contenus adultes masqués (catégories « Adultes », « XXX », « +18 »…). " +
                    "Créez un code pour pouvoir les afficher."
            },
            style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
            modifier = Modifier.padding(top = 6.dp).testTag("parentalStatus"),
        )
        Spacer(Modifier.height(14.dp))
        val s = step
        if (s == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    !hasPin -> AuraButton("Créer un code", onClick = { message = null; step = PinStep.CREATE },
                        modifier = buttonModifier("pinCreate").testTag("pinCreate"))
                    unlocked -> AuraButton("Masquer les contenus adultes", onClick = { parental.lock(); message = null },
                        modifier = buttonModifier("pinLock").testTag("pinLock"))
                    else -> AuraButton("Afficher les contenus adultes", onClick = {
                        message = parental.waitSeconds().takeIf { it > 0 }?.let { lockedMessage(parental) }
                        if (message == null) step = PinStep.UNLOCK
                    }, modifier = buttonModifier("pinUnlock").testTag("pinUnlock"))
                }
                if (hasPin) {
                    AuraButton("Changer le code", onClick = { message = null; step = PinStep.CHANGE_CURRENT },
                        modifier = buttonModifier("pinChange").testTag("pinChange"))
                }
            }
        } else {
            PinPad(
                prompt = s.prompt,
                busy = busy,
                resetKey = s,
                onSubmit = ::submit,
                onCancel = { close(null) },
            )
        }
        message?.let {
            Text(it, style = AuraTheme.type.body, color = AuraColors.OnSurface,
                modifier = Modifier.padding(top = 10.dp).testTag("parentalMessage"))
        }
        if (hasPin) {
            Text(
                "Code oublié : effacez les données d'AURA dans les paramètres Android du téléviseur (vos sources devront être ajoutées de nouveau).",
                style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

private fun lockedMessage(parental: Parental) =
    "Trop d'essais. Réessayez dans ${parental.waitSeconds().coerceAtLeast(1)} s."

/**
 * Pavé de saisie à la télécommande : touches 0–9 directes, ou pavé à l'écran avec les flèches et OK.
 * Les chiffres ne sont jamais affichés, seulement des points.
 */
@Composable
private fun PinPad(prompt: String, busy: Boolean, resetKey: Any, onSubmit: (String) -> Unit, onCancel: () -> Unit) {
    var pin by remember(resetKey) { mutableStateOf("") }
    val firstKey = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(resetKey) {
        firstKey.requestFocus()
        bringIntoView.bringIntoView() // le pavé entier, pas seulement la touche « 1 »
    }

    fun push(d: Int) {
        if (busy || pin.length >= Parental.PIN_LENGTH) return
        pin += d
        if (pin.length == Parental.PIN_LENGTH) { val p = pin; pin = ""; onSubmit(p) }
    }

    Row(
        Modifier
            .bringIntoViewRequester(bringIntoView)
            .clip(RoundedCornerShape(AuraTvMetrics.CornerRadius))
            .background(AuraColors.Surface)
            .padding(24.dp)
            .testTag("pinPad")
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val code = e.key.nativeKeyCode
                when (code) {
                    in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> { push(code - AndroidKeyEvent.KEYCODE_0); true }
                    in AndroidKeyEvent.KEYCODE_NUMPAD_0..AndroidKeyEvent.KEYCODE_NUMPAD_9 -> { push(code - AndroidKeyEvent.KEYCODE_NUMPAD_0); true }
                    AndroidKeyEvent.KEYCODE_DEL -> { pin = pin.dropLast(1); true }
                    else -> false
                }
            },
        horizontalArrangement = Arrangement.spacedBy(40.dp),
    ) {
        // À gauche : consigne et points ; à droite : pavé 3 × 4 (tient entièrement à l'écran).
        Column(Modifier.width(360.dp)) {
            Text(prompt, style = AuraTheme.type.title, modifier = Modifier.testTag("pinPrompt"))
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("pinDots")) {
                repeat(Parental.PIN_LENGTH) { i ->
                    Box(
                        Modifier.size(22.dp).clip(CircleShape)
                            .background(if (i < pin.length) AuraColors.OnSurface else AuraColors.Background)
                            .border(2.dp, AuraColors.OnSurfaceMuted, CircleShape),
                    )
                }
                if (busy) Text("Vérification…", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "Touches 0 à 9 de la télécommande, ou flèches et OK.",
                style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
            )
        }
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "Annuler"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        val m = Modifier.width(if (k == "Annuler") 150.dp else 96.dp).testTag("pinKey_$k")
                        AuraButton(
                            k,
                            onClick = {
                                when (k) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "Annuler" -> onCancel()
                                    else -> push(k.toInt())
                                }
                            },
                            modifier = if (k == "1") m.focusRequester(firstKey) else m,
                        )
                    }
                }
            }
        }
    }
}
