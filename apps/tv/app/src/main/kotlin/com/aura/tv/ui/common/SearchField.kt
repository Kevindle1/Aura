package com.aura.tv.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import kotlinx.coroutines.delay
import java.text.Normalizer

/**
 * Barre de recherche d'une page (Films, Séries, Direct) : filtre la page pendant la frappe.
 * Au pavé directionnel, elle se traverse sans ouvrir le clavier ; OK ouvre la saisie, « OK » du clavier la ferme.
 */
@Composable
fun TvSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    tag: String,
    modifier: Modifier = Modifier,
    width: Dp = 420.dp,
    icon: androidx.compose.ui.graphics.vector.ImageVector = AuraIcons.Search,
) {
    var editing by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    val surface = remember { FocusRequester() }
    val input = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val shape = RoundedCornerShape(26.dp)

    LaunchedEffect(editing) {
        if (editing) { delay(16); input.tryRequestFocus(); keyboard?.show() }
    }

    if (editing) {
        Row(
            modifier.width(width).height(52.dp)
                .border(2.dp, AuraColors.FocusRing, shape)
                .background(AuraColors.SurfaceRaised, shape)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = AuraColors.OnSurface, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = AuraTheme.type.body.copy(color = AuraColors.OnSurface),
                cursorBrush = SolidColor(AuraColors.OnSurface),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = {
                    editing = false; keyboard?.hide(); surface.tryRequestFocus()
                }),
                modifier = Modifier.weight(1f).focusRequester(input)
                    .onFocusChanged {
                        if (it.isFocused) inputFocused = true
                        else if (inputFocused) { inputFocused = false; editing = false }
                    }
                    .testTag("${tag}Input"),
            )
        }
    } else {
        Surface(
            onClick = { editing = true },
            modifier = modifier.width(width).height(52.dp).focusRequester(surface).testTag(tag),
            shape = ClickableSurfaceDefaults.shape(shape),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = AuraColors.Surface,
                contentColor = AuraColors.OnSurfaceMuted,
                focusedContainerColor = AuraColors.OnSurface,
                focusedContentColor = AuraColors.Background,
            ),
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = LocalContentColor.current, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Box(Modifier.weight(1f)) {
                    Text(
                        query.ifEmpty { placeholder },
                        style = AuraTheme.type.body,
                        color = if (query.isEmpty()) LocalContentColor.current else LocalContentColor.current,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Recherche tolérante : sans accents ni casse, chaque mot saisi doit apparaître (« fr 2 » trouve « France 2 »). */
object SearchText {
    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase().trim()

    fun words(query: String): List<String> = normalize(query).split(' ').filter { it.isNotEmpty() }

    /** [normalized] : texte déjà passé par [normalize]. */
    fun matches(normalized: String, words: List<String>): Boolean = words.all { normalized.contains(it) }

    private val MARKS = Regex("\\p{Mn}+")
}
