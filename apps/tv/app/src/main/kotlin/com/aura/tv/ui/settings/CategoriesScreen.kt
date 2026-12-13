package com.aura.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.AuraChip
import com.aura.tv.designsystem.components.SingleLineText
import com.aura.tv.sources.CatalogFilter
import com.aura.tv.sources.GroupInfo
import com.aura.tv.sources.GroupKind
import com.aura.tv.sources.SourcesCatalog
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.tryRequestFocus
import java.text.NumberFormat
import java.util.Locale

/**
 * Réglages › Catégories : masquer des pays / langues entiers ou des catégories des sources.
 * Rien n'est supprimé : les contenus masqués réapparaissent dès qu'on les réaffiche.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoriesScreen(onBack: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val prefs = container.catalogPrefs
    val catalog = container.catalog as? SourcesCatalog
    val groups by produceState<List<GroupInfo>?>(null, catalog) { value = catalog?.groups().orEmpty() }
    val filter = prefs?.state?.collectAsState()?.value ?: CatalogFilter()
    var kind by remember { mutableStateOf(GroupKind.LIVE) }
    val first = remember { FocusRequester() }
    val loaded = groups

    LaunchedEffect(loaded != null) { withFrameNanos { }; first.tryRequestFocus() }

    LazyColumn(
        Modifier.fillMaxSize().background(AuraColors.Background).testTag("categories"),
        contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 12.dp)) {
                Text("Catégories", style = AuraTheme.type.headline)
                Text(
                    "Masquez les pays et les catégories que vous ne regardez pas. Rien n'est supprimé : tout revient en un clic.",
                    style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        if (loaded == null) {
            item {
                Text("Lecture des catégories…", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.testTag("categoriesLoading"))
                Text(
                    "Sur un très gros abonnement, le catalogue est d'abord préparé sur ce téléviseur : cela peut prendre une minute.",
                    style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 8.dp),
                )
            }
            return@LazyColumn
        }
        if (loaded.isEmpty() || prefs == null) {
            item {
                Text(
                    if ((container.sources?.sources?.value).isNullOrEmpty()) "Aucune catégorie pour l'instant : elles apparaissent après l'ajout d'une playlist M3U ou d'un serveur Xtream Codes."
                    else "Vos sources ne fournissent aucune catégorie. Les titres restent visibles dans Films, Séries et Direct.",
                    style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.testTag("noCategories"),
                )
                AuraButton("Retour", onClick = onBack, modifier = Modifier.padding(top = 16.dp).focusRequester(first))
            }
            return@LazyColumn
        }
        val prefixes = loaded.filter { it.prefix != null }.groupBy { it.prefix!! }
            .map { (p, list) -> p to list.sumOf { it.count } }.sortedByDescending { it.second }
        if (prefixes.size > 1) {
            item {
                Text("Pays et langues", style = AuraTheme.type.title, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    prefixes.forEachIndexed { i, (prefix, count) ->
                        val shown = prefix !in filter.hiddenPrefixes
                        AuraChip(
                            text = "$prefix  ${formatCount(count)}",
                            selected = shown,
                            dot = if (shown) AuraColors.AccentBright else AuraColors.OnSurfaceMuted.copy(alpha = 0.4f),
                            onClick = { prefs.togglePrefix(prefix) },
                            modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).testTag("prefix_$prefix"),
                        )
                    }
                }
                Text(
                    "Pastille verte : affiché. Les pays masqués disparaissent du direct, des films et des séries.",
                    style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        item {
            Row(
                Modifier.padding(top = 22.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GroupKind.entries.filter { k -> loaded.any { it.kind == k } }.forEachIndexed { i, k ->
                    AuraChip(
                        text = "${k.label}  ${loaded.count { it.kind == k }}",
                        selected = kind == k,
                        onClick = { kind = k },
                        modifier = (if (prefixes.size <= 1 && i == 0) Modifier.focusRequester(first) else Modifier).testTag("kind_${k.name}"),
                    )
                }
                Spacer(Modifier.width(18.dp))
                if (!filter.isEmpty) {
                    AuraButton("Tout afficher", onClick = { prefs.showEverything() }, modifier = Modifier.testTag("showAll"))
                }
            }
        }
        items(loaded.filter { it.kind == kind }, key = { it.key }) { g ->
            val byPrefix = g.prefix != null && g.prefix in filter.hiddenPrefixes
            CategoryRow(
                group = g,
                hidden = g.key in filter.hiddenGroups || byPrefix,
                reason = if (byPrefix) "Masquée avec le pays ${g.prefix}" else null,
                onClick = { if (byPrefix) prefs.togglePrefix(g.prefix!!) else prefs.toggleGroup(g.key) },
            )
        }
    }
}

@Composable
private fun CategoryRow(group: GroupInfo, hidden: Boolean, reason: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(60.dp).testTag("group_${group.raw}"),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(AuraTvMetrics.CornerRadius)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.01f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = AuraColors.Surface,
            contentColor = AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (hidden) AuraIcons.Plus else AuraIcons.Check, contentDescription = null,
                tint = if (hidden) LocalContentColor.current.copy(alpha = 0.45f) else LocalContentColor.current,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                SingleLineText(
                    group.label, AuraTheme.type.title,
                    color = LocalContentColor.current.copy(alpha = if (hidden) 0.55f else 1f),
                )
                if (group.raw != group.label || reason != null) {
                    SingleLineText(
                        reason ?: group.raw, AuraTheme.type.label,
                        color = LocalContentColor.current.copy(alpha = 0.6f),
                    )
                }
            }
            Text(
                "${formatCount(group.count)}  ·  ${if (hidden) "Masquée" else "Affichée"}",
                style = AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.75f),
            )
        }
    }
}

private fun formatCount(n: Int): String = NumberFormat.getIntegerInstance(Locale.FRANCE).format(n)
