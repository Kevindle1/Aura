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
import com.aura.tv.sources.GroupKind
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.tryRequestFocus
import java.text.NumberFormat
import java.util.Locale

import androidx.compose.runtime.mutableStateMapOf
import com.aura.tv.model.CountryPrefix
import com.aura.tv.sources.ImportSelection
import com.aura.tv.sources.M3uConnector
import com.aura.tv.sources.RemoteCategory
import com.aura.tv.sources.SourceException

/**
 * Réglages › Sources › Choisir les catégories (serveurs Xtream) : seules les catégories cochées sont
 * téléchargées, comme sur OCTO+. Moins d'attente au démarrage et moins de mémoire sur le téléviseur.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportScreen(sourceId: String, onDone: () -> Unit) {
    val manager = LocalAppContainer.current.sources
    val source = manager?.sources?.collectAsState()?.value?.firstOrNull { it.config.id == sourceId }
    var categories by remember { mutableStateOf<List<RemoteCategory>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    // Sélection en cours d'édition, par type. Pas encore de choix : tout est coché.
    val chosen = remember { mutableStateMapOf<GroupKind, Set<String>>() }
    var kind by remember { mutableStateOf(GroupKind.LIVE) }
    val first = remember { FocusRequester() }

    LaunchedEffect(sourceId) {
        try {
            val list = manager?.categories(sourceId).orEmpty()
            GroupKind.entries.forEach { k ->
                val all = list.filter { it.kind == k }.map { it.id }.toSet()
                chosen[k] = source?.config?.selection?.of(k)?.intersect(all) ?: all
            }
            categories = list
            kind = GroupKind.entries.firstOrNull { k -> list.any { it.kind == k } } ?: GroupKind.LIVE
        } catch (e: SourceException) {
            error = e.message ?: "Le serveur n'a pas répondu."
            categories = emptyList()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            error = "Le serveur n'a pas répondu. Vérifiez la connexion puis réessayez."
            categories = emptyList()
        }
        withFrameNanos { }
        first.tryRequestFocus()
    }

    val loaded = categories
    LazyColumn(
        Modifier.fillMaxSize().background(AuraColors.Background).testTag("importScreen"),
        contentPadding = PaddingValues(horizontal = AuraTvMetrics.SafeHorizontal, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 12.dp)) {
                Text("Catégories à importer", style = AuraTheme.type.headline)
                Text(
                    "Cochez seulement ce que vous regardez : AURA ne télécharge que ces catégories. Moins d'attente au démarrage, et vous pouvez changer d'avis à tout moment.",
                    style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        if (loaded == null) {
            item { Text("Lecture des catégories du serveur…", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.testTag("importLoading")) }
            return@LazyColumn
        }
        if (error != null || loaded.isEmpty()) {
            item {
                Text(
                    error ?: "Ce serveur ne fournit pas de catégories : tout son catalogue est importé.",
                    style = AuraTheme.type.body, color = if (error != null) AuraColors.Error else AuraColors.OnSurfaceMuted,
                    modifier = Modifier.testTag("importError"),
                )
                AuraButton("Retour", onClick = onDone, modifier = Modifier.padding(top = 16.dp).focusRequester(first))
            }
            return@LazyColumn
        }
        val ofKind = loaded.filter { it.kind == kind }
        val sel = chosen[kind].orEmpty()
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                AuraButton(
                    "Importer la sélection",
                    onClick = {
                        var selection = ImportSelection()
                        GroupKind.entries.forEach { k ->
                            val all = loaded.filter { it.kind == k }.map { it.id }.toSet()
                            val picked = chosen[k].orEmpty()
                            // Tout coché : « tout », y compris les catégories que le serveur ajoutera.
                            selection = selection.with(k, if (picked.containsAll(all)) null else picked)
                        }
                        manager?.chooseInBackground(sourceId, selection)
                        onDone()
                    },
                    icon = AuraIcons.Check,
                    modifier = Modifier.focusRequester(first).testTag("importSave"),
                )
                AuraButton("Annuler", onClick = onDone, modifier = Modifier.testTag("importCancel"))
            }
            val total = GroupKind.entries.sumOf { k -> chosen[k].orEmpty().size }
            Text(
                "$total catégories sur ${loaded.size} seront importées. La synchronisation démarre dès l'enregistrement.",
                style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 10.dp).testTag("importSummary"),
            )
        }
        item {
            Row(
                Modifier.padding(top = 18.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GroupKind.entries.filter { k -> loaded.any { it.kind == k } }.forEach { k ->
                    AuraChip(
                        text = "${k.label}  ${chosen[k].orEmpty().size}/${loaded.count { it.kind == k }}",
                        selected = kind == k,
                        onClick = { kind = k },
                        modifier = Modifier.testTag("importKind_${k.name}"),
                    )
                }
                Spacer(Modifier.width(18.dp))
                AuraButton("Tout cocher", onClick = { chosen[kind] = ofKind.map { it.id }.toSet() }, modifier = Modifier.testTag("importAll"))
                AuraButton("Tout décocher", onClick = { chosen[kind] = emptySet() }, modifier = Modifier.testTag("importNone"))
            }
        }
        // Pays et langues : un clic coche ou décoche toutes leurs catégories.
        val prefixes = ofKind.groupBy { CountryPrefix.code(it.name) ?: "Autres" }.entries.sortedByDescending { it.value.size }
        if (prefixes.size > 1) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    prefixes.forEach { (prefix, list) ->
                        val ids = list.map { it.id }.toSet()
                        val on = sel.containsAll(ids)
                        AuraChip(
                            text = "$prefix  ${list.size}",
                            selected = on,
                            dot = if (on) AuraColors.AccentBright else if (ids.any { it in sel }) AuraColors.Accent else AuraColors.OnSurfaceMuted.copy(alpha = 0.4f),
                            onClick = { chosen[kind] = if (on) sel - ids else sel + ids },
                            modifier = Modifier.testTag("importPrefix_$prefix"),
                        )
                    }
                }
            }
        }
        items(ofKind, key = { "${it.kind}:${it.id}" }) { c ->
            val on = c.id in sel
            ImportRow(c, on) { chosen[kind] = if (on) sel - c.id else sel + c.id }
        }
    }
}

@Composable
private fun ImportRow(category: RemoteCategory, on: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(60.dp).testTag("importCat_${category.id}"),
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
                if (on) AuraIcons.Check else AuraIcons.Plus, contentDescription = null,
                tint = if (on) LocalContentColor.current else LocalContentColor.current.copy(alpha = 0.45f),
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(16.dp))
            SingleLineText(
                M3uConnector.cleanGroup(category.name) ?: category.name, AuraTheme.type.title,
                color = LocalContentColor.current.copy(alpha = if (on) 1f else 0.55f),
                modifier = Modifier.weight(1f),
            )
            CountryPrefix.code(category.name)?.let {
                Text(it, style = AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.7f))
                Spacer(Modifier.width(18.dp))
            }
            Text(if (on) "Importée" else "Ignorée", style = AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.75f))
        }
    }
}
