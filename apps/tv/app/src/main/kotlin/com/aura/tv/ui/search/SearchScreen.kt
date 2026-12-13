package com.aura.tv.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.PosterCard
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.Series
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.shell.TopBarHeight
import kotlinx.coroutines.delay

/**
 * Recherche (prototype) : sur le catalogue local, insensible aux accents et à la casse.
 * La recherche plein texte indexée (FTS) arrivera avec la base Room à l'étape 3.
 */
@Composable
fun SearchScreen(navigator: AuraNavigator) {
    val catalog = LocalAppContainer.current.catalog
    val field = rememberTextFieldState()
    val query = field.text.toString()
    val results by produceState<List<MediaItem>>(emptyList(), query) {
        delay(150) // évite une requête par frappe
        value = if (query.isBlank()) emptyList() else catalog.search(query)
    }
    var fieldFocused by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(top = TopBarHeight + 20.dp)) {
        Row(
            Modifier
                .padding(horizontal = AuraTvMetrics.SafeHorizontal)
                .width(520.dp)
                .height(48.dp)
                .background(AuraColors.OnSurface.copy(alpha = if (fieldFocused) 0.16f else 0.08f), RoundedCornerShape(24.dp))
                .border(2.dp, if (fieldFocused) AuraColors.FocusRing else AuraColors.OnSurface.copy(alpha = 0f), RoundedCornerShape(24.dp))
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AuraIcons.Search, contentDescription = null, tint = AuraColors.OnSurfaceMuted, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Films, séries, chaînes…", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
                BasicTextField(
                    state = field,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = AuraTheme.type.body,
                    cursorBrush = SolidColor(AuraColors.OnSurface),
                    modifier = Modifier.onFocusChanged { fieldFocused = it.isFocused },
                )
            }
        }
        Spacer(Modifier.height(28.dp))
        if (query.isNotBlank() && results.isEmpty()) {
            Text(
                "Aucun résultat pour « $query ».",
                style = AuraTheme.type.body,
                color = AuraColors.OnSurfaceMuted,
                modifier = Modifier.padding(horizontal = AuraTvMetrics.SafeHorizontal),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(results, key = { it.id.value }) { item ->
                PosterCard(
                    title = item.title,
                    poster = item.poster,
                    width = 124.dp,
                    onClick = {
                        when (item) {
                            is Movie -> navigator.openMovie(item.id)
                            is Series -> navigator.openSeries(item.id)
                        }
                    },
                )
            }
        }
    }
}
