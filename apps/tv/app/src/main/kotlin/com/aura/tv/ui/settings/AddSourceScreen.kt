package com.aura.tv.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.sources.SourceDraft
import com.aura.tv.sources.SourceException
import com.aura.tv.sources.SourceField
import com.aura.tv.sources.SourceType
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.tryRequestFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ajout d'une source en deux temps : choix du type, puis formulaire et « Tester et ajouter ».
 * Rien n'est enregistré tant que la connexion et la lecture du catalogue n'ont pas réussi.
 */
@Composable
fun AddSourceScreen(onDone: () -> Unit) {
    var type by rememberSaveable { mutableStateOf<SourceType?>(null) }
    BackHandler(enabled = type != null) { type = null }
    Box(Modifier.fillMaxSize().background(AuraColors.Background)) {
        when (val t = type) {
            null -> TypePicker(onPick = { type = it })
            else -> SourceForm(t, onDone = onDone, onCancel = { type = null })
        }
    }
}

@Composable
private fun TypePicker(onPick: (SourceType) -> Unit) {
    val types = LocalAppContainer.current.sources?.types ?: SourceType.entries
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(16); first.tryRequestFocus() }
    Column(
        Modifier.fillMaxSize().padding(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 40.dp).testTag("typePicker"),
    ) {
        Text("Ajouter une source", style = AuraTheme.type.headline)
        Text("Quel type de source voulez-vous ajouter ?", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
            modifier = Modifier.padding(top = 6.dp, bottom = 28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            types.forEachIndexed { i, t ->
                Surface(
                    onClick = { onPick(t) },
                    modifier = Modifier.weight(1f).height(200.dp).testTag("type_${t.name}")
                        .then(if (i == 0) Modifier.focusRequester(first) else Modifier),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = AuraColors.Surface,
                        contentColor = AuraColors.OnSurface,
                        focusedContainerColor = AuraColors.SurfaceRaised,
                        focusedContentColor = AuraColors.OnSurface,
                    ),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = androidx.tv.material3.Border(
                            androidx.compose.foundation.BorderStroke(2.dp, AuraColors.FocusRing),
                            shape = RoundedCornerShape(10.dp),
                        ),
                    ),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        TypeBadge(t, size = 48)
                        Spacer(Modifier.height(18.dp))
                        Text(t.label, style = AuraTheme.type.title)
                        Spacer(Modifier.height(6.dp))
                        Text(t.description, style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        Text(
            "Les portails « Stalker / MAG » ne sont pas pris en charge : ils exigent d'imiter l'adresse MAC d'un boîtier.",
            style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
        )
    }
}

private fun SourceField.label(type: SourceType) = when (this) {
    SourceField.NAME -> "Nom affiché"
    SourceField.URL -> type.urlLabel
    SourceField.EPG_URL -> "Guide des programmes XMLTV (facultatif)"
    SourceField.USERNAME -> if (type == SourceType.XTREAM) "Identifiant" else "Nom d'utilisateur"
    SourceField.PASSWORD -> "Mot de passe"
}

private fun SourceField.hint(type: SourceType) = when (this) {
    SourceField.NAME -> "Par défaut : ${type.label}"
    SourceField.URL -> type.urlHint
    SourceField.EPG_URL -> "Sinon, celui annoncé par la playlist"
    SourceField.USERNAME -> ""
    SourceField.PASSWORD -> "Chiffré sur ce téléviseur, jamais envoyé à AURA"
}

@Composable
private fun SourceForm(type: SourceType, onDone: () -> Unit, onCancel: () -> Unit) {
    val manager = LocalAppContainer.current.sources
    val values = remember(type) { mutableStateMapOf<SourceField, String>() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var success by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val firstField = remember { FocusRequester() }
    val submit = remember { FocusRequester() }
    LaunchedEffect(type) { delay(16); firstField.tryRequestFocus() }

    fun send() {
        if (busy || manager == null) return
        busy = true; error = null
        scope.launch {
            try {
                val added = manager.add(
                    SourceDraft(
                        type = type,
                        name = values[SourceField.NAME].orEmpty().ifBlank { type.label },
                        url = values[SourceField.URL].orEmpty(),
                        username = values[SourceField.USERNAME].orEmpty(),
                        password = values[SourceField.PASSWORD].orEmpty(),
                        epgUrl = values[SourceField.EPG_URL].orEmpty(),
                    ),
                    onProgress = { progress = it },
                )
                success = listOfNotNull(
                    added.channelCount.takeIf { it > 0 }?.let { plural(it, "chaîne", "chaînes") },
                    added.movieCount.takeIf { it > 0 }?.let { plural(it, "film", "films") },
                    added.seriesCount.takeIf { it > 0 }?.let { plural(it, "série", "séries") },
                ).joinToString(" · ").ifEmpty { "aucun contenu trouvé" } +
                    (if (added.channelCount > 0) ". Le guide des programmes se charge en arrière-plan." else "")
                busy = false
                delay(2500)
                onDone()
            } catch (e: SourceException) {
                error = e.message
            } catch (e: Exception) {
                error = "Ajout impossible. Vérifiez les informations saisies."
            } finally {
                busy = false
                progress = null
            }
        }
    }

    Row(Modifier.fillMaxSize().padding(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 36.dp).testTag("sourceForm")) {
        Column(Modifier.width(260.dp)) {
            TypeBadge(type, size = 56)
            Spacer(Modifier.height(16.dp))
            Text(type.label, style = AuraTheme.type.headline)
            Spacer(Modifier.height(8.dp))
            Text(type.description, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
            Spacer(Modifier.height(16.dp))
            Text(
                "Les identifiants restent sur ce téléviseur, chiffrés. Ils ne servent qu'à joindre le serveur que vous indiquez.",
                style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
            )
        }
        Spacer(Modifier.width(40.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            type.fields.forEachIndexed { i, field ->
                TvTextField(
                    label = field.label(type),
                    hint = field.hint(type),
                    value = values[field].orEmpty(),
                    onValueChange = { values[field] = it; error = null },
                    secret = field == SourceField.PASSWORD,
                    masked = field == SourceField.URL || field == SourceField.EPG_URL,
                    keyboard = when (field) {
                        SourceField.URL, SourceField.EPG_URL -> KeyboardType.Uri
                        SourceField.PASSWORD -> KeyboardType.Password
                        else -> KeyboardType.Text
                    },
                    tag = field.name,
                    modifier = if (i == 0) Modifier.focusRequester(firstField) else Modifier,
                    onImeDone = { if (i == type.fields.lastIndex) submit.tryRequestFocus() },
                )
                Spacer(Modifier.height(10.dp))
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AuraButton(
                    when {
                        success != null -> "Ajoutée"
                        busy -> progress ?: "Connexion…"
                        else -> "Tester et ajouter"
                    },
                    onClick = ::send,
                    icon = AuraIcons.Check,
                    modifier = Modifier.focusRequester(submit).testTag("submitSource"),
                )
                AuraButton("Annuler", onClick = onCancel, modifier = Modifier.testTag("cancelSource"))
            }
            Spacer(Modifier.height(12.dp))
            when {
                success != null -> Text("Source ajoutée : $success", style = AuraTheme.type.body, color = AuraColors.AccentBright,
                    modifier = Modifier.testTag("formSuccess"))
                busy -> Text("Connexion au serveur et lecture du catalogue…", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
                error != null -> Text(error!!, style = AuraTheme.type.body, color = AuraColors.Error, modifier = Modifier.testTag("formError"))
            }
        }
    }
}

/**
 * Champ de saisie adapté à la télécommande : le parcourir au pavé directionnel n'ouvre pas le clavier ;
 * OK passe en édition (clavier à l'écran), « Suivant » / « OK » du clavier en sort.
 */
@Composable
private fun TvTextField(
    label: String,
    hint: String,
    value: String,
    onValueChange: (String) -> Unit,
    secret: Boolean,
    keyboard: KeyboardType,
    /** Adresse : le mot de passe éventuellement présent dans l'URL est masqué hors édition. */
    masked: Boolean = false,
    tag: String,
    modifier: Modifier = Modifier,
    onImeDone: () -> Unit = {},
) {
    var editing by remember { mutableStateOf(false) }
    // onFocusChanged est appelé une première fois « non focalisé » : on ne quitte l'édition qu'après un vrai focus.
    var inputFocused by remember { mutableStateOf(false) }
    val surface = remember { FocusRequester() }
    val input = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(8.dp)

    LaunchedEffect(editing) {
        if (editing) { delay(16); input.tryRequestFocus(); keyboardController?.show() }
    }
    fun finish() {
        editing = false
        keyboardController?.hide()
        surface.tryRequestFocus()
        onImeDone()
    }

    Column(modifier.fillMaxWidth()) {
        Text(label, style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(bottom = 4.dp))
        if (editing) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = AuraTheme.type.body.copy(color = AuraColors.OnSurface),
                cursorBrush = SolidColor(AuraColors.OnSurface),
                visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ImeAction.Done, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onDone = { finish() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .focusRequester(input)
                    .onFocusChanged {
                        if (it.isFocused) inputFocused = true
                        else if (inputFocused) { inputFocused = false; editing = false }
                    }
                    .border(2.dp, AuraColors.FocusRing, shape)
                    .background(AuraColors.SurfaceRaised, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("input_$tag"),
            )
        } else {
            Surface(
                onClick = { editing = true },
                modifier = Modifier.fillMaxWidth().height(46.dp).focusRequester(surface).testTag("field_$tag"),
                shape = ClickableSurfaceDefaults.shape(shape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.0f),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = AuraColors.Surface,
                    contentColor = AuraColors.OnSurface,
                    focusedContainerColor = AuraColors.SurfaceRaised,
                    focusedContentColor = AuraColors.OnSurface,
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = androidx.tv.material3.Border(androidx.compose.foundation.BorderStroke(2.dp, AuraColors.FocusRing), shape = shape),
                ),
            ) {
                Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    val shown = when {
                        secret -> "•".repeat(value.length)
                        masked -> maskUrlSecrets(value)
                        else -> value
                    }
                    Text(
                        shown.ifEmpty { hint },
                        style = AuraTheme.type.body,
                        color = if (shown.isEmpty()) AuraColors.OnSurfaceMuted else LocalContentColor.current,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun plural(n: Int, one: String, many: String) = "$n ${if (n > 1) many else one}"

private val URL_SECRET = Regex("""(?i)((?:password|pass|pwd|token|api_?key)=)([^&#]+)""")

/** « …?username=bob&password=xyz » → « …?username=bob&password=••• ». */
fun maskUrlSecrets(url: String): String = URL_SECRET.replace(url) { it.groupValues[1] + "•••" }
