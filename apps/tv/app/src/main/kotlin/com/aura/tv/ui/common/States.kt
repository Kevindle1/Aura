package com.aura.tv.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.components.AuraButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraTheme

/** État vide : utilisé en production tant qu'aucune source n'est configurée (aucun contenu fictif). */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().padding(48.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = AuraTheme.type.headline, textAlign = TextAlign.Center)
        Text(
            message,
            style = AuraTheme.type.body,
            color = AuraColors.OnSurfaceMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp).widthIn(max = 520.dp),
        )
        if (actionLabel != null) {
            val focus = remember { FocusRequester() }
            AuraButton(
                actionLabel,
                onClick = onAction,
                icon = AuraIcons.Plus,
                modifier = Modifier.padding(top = 28.dp).focusRequester(focus).testTag("emptyAction"),
            )
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
    }
}
