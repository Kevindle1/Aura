package com.aura.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.AuraTvMetrics
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.SingleLineText
import com.aura.tv.sources.SourceState
import com.aura.tv.sources.SourceType
import com.aura.tv.ui.AuraNavigator
import com.aura.tv.ui.LocalAppContainer
import com.aura.tv.ui.common.rememberEntryFocus
import com.aura.tv.ui.shell.LocalAllowFocusGrab
import com.aura.tv.ui.shell.TopBarHeight
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/** Réglages : sources de l'utilisateur (ajout, synchronisation, suppression) et contrôle parental. */
@Composable
fun SettingsScreen(navigator: AuraNavigator) {
    val container = LocalAppContainer.current
    val manager = container.sources
    val sources by (manager?.sources ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SourceState>()) }).collectAsState()
    val entry = rememberEntryFocus("settings", LocalAllowFocusGrab.current)
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<String?>(null) }

    // Liste coupée sous la barre du haut : le texte ne passe jamais derrière les onglets en défilant.
    LazyColumn(
        Modifier.fillMaxSize().padding(top = TopBarHeight).clipToBounds().testTag("settings"),
        contentPadding = PaddingValues(
            start = AuraTvMetrics.SafeHorizontal, end = AuraTvMetrics.SafeHorizontal,
            top = 20.dp, bottom = 40.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Sources", style = AuraTheme.type.headline)
                Text(
                    "Vos chaînes, films et séries viennent de vos propres sources. AURA ne fournit ni n'héberge aucun contenu.",
                    style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        item {
            with(entry) {
                AuraButton(
                    "Ajouter une source",
                    onClick = navigator.openAddSource,
                    icon = AuraIcons.Plus,
                    modifier = Modifier.focusRequester(entry.default).remembered("add").testTag("addSource"),
                )
            }
        }
        if (sources.isEmpty()) {
            item {
                Text(
                    "Aucune source pour l'instant. Ajoutez une playlist M3U, un serveur Xtream Codes, Jellyfin ou Emby : " +
                        "le direct, le guide, les films et les séries apparaîtront dans AURA.",
                    style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
                    modifier = Modifier.testTag("noSources"),
                )
            }
        }
        items(sources, key = { it.config.id }) { s ->
            val id = s.config.id
            SourceRow(
                state = s,
                confirmingDelete = confirmDelete == id,
                onSync = { manager?.syncInBackground(id) },
                onDelete = {
                    if (confirmDelete == id) {
                        confirmDelete = null
                        scope.launch { manager?.remove(id) }
                    } else confirmDelete = id
                },
                buttonModifier = { key -> with(entry) { Modifier.remembered("$id:$key") } },
            )
        }
        if (sources.isNotEmpty() && container.catalogPrefs != null) {
            item {
                Column(Modifier.padding(top = 18.dp)) {
                    Text("Catégories", style = AuraTheme.type.headline)
                    Text(
                        "Masquez des pays ou des catégories entières pour garder un catalogue lisible.",
                        style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                    )
                    with(entry) {
                        AuraButton(
                            "Gérer les catégories", onClick = navigator.openCategories,
                            modifier = Modifier.remembered("categories").testTag("openCategories"),
                        )
                    }
                }
            }
        }
        container.parental?.let { parental ->
            item {
                ParentalSection(parental) { key -> with(entry) { Modifier.remembered("parental:$key") } }
            }
        }
        item {
            UpdateSection(buttonModifier = { key -> with(entry) { Modifier.remembered("update:$key") } })
        }
        item {
            CrashNotice(buttonModifier = { key -> with(entry) { Modifier.remembered("crash:$key") } })
        }
        item {
            Text(
                "Numérotation des chaînes : ${container.channelPlan.source}. Les chaînes absentes du plan sont numérotées à partir de 1000.",
                style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun SourceRow(
    state: SourceState,
    confirmingDelete: Boolean,
    onSync: () -> Unit,
    onDelete: () -> Unit,
    buttonModifier: (String) -> Modifier,
) {
    val c = state.config
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AuraTvMetrics.CornerRadius))
            .background(if (focused) AuraColors.SurfaceRaised else AuraColors.Surface)
            .onFocusChanged { focused = it.hasFocus }
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("source_${c.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TypeBadge(c.type)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            SingleLineText(c.name, style = AuraTheme.type.title)
            SingleLineText(
                listOfNotNull(c.type.label, serverLabel(c.serverUrl)).joinToString("  ·  "),
                style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
            )
            Spacer(Modifier.height(4.dp))
            val (status, color) = statusLine(state)
            SingleLineText(status, style = AuraTheme.type.label, color = color, modifier = Modifier.testTag("status_${c.id}"))
            if (c.serverUrl.startsWith("http://")) {
                SingleLineText("Connexion non chiffrée (HTTP)",
                    style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted)
            }
        }
        Spacer(Modifier.width(16.dp))
        Row(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AuraButton(
                if (state.status == SourceState.Status.SYNCING) "Synchronisation…" else "Synchroniser",
                onClick = onSync,
                icon = AuraIcons.Restart,
                modifier = buttonModifier("sync").testTag("sync_${c.id}"),
            )
            AuraButton(
                if (confirmingDelete) "Confirmer la suppression" else "Supprimer",
                onClick = onDelete,
                modifier = buttonModifier("delete").testTag("delete_${c.id}"),
            )
        }
    }
}

@Composable
fun TypeBadge(type: SourceType, size: Int = 52) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)).background(AuraColors.Accent),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            when (type) {
                SourceType.M3U -> "M3U"
                SourceType.XTREAM -> "XC"
                SourceType.JELLYFIN -> "JF"
                SourceType.EMBY -> "EM"
            },
            style = AuraTheme.type.label.copy(fontWeight = FontWeight.Bold),
            color = AuraColors.OnSurface,
        )
    }
}

/** Hôte seul (jamais de chemin ni de requête : ils peuvent contenir des identifiants). */
private fun serverLabel(url: String): String? =
    url.takeIf { it.isNotEmpty() }?.let { runCatching { java.net.URI(it).let { u -> if (u.port > 0) "${u.host}:${u.port}" else u.host } }.getOrNull() }

private fun count(n: Int, one: String, many: String): String =
    "${NumberFormat.getIntegerInstance(Locale.FRANCE).format(n)} ${if (n > 1) many else one}"

private fun statusLine(s: SourceState): Pair<String, androidx.compose.ui.graphics.Color> {
    val counts = listOfNotNull(
        s.channelCount.takeIf { it > 0 }?.let { count(it, "chaîne", "chaînes") },
        s.movieCount.takeIf { it > 0 }?.let { count(it, "film", "films") },
        s.seriesCount.takeIf { it > 0 }?.let { count(it, "série", "séries") },
        s.guideCount.takeIf { it > 0 }?.let { "guide : ${count(it, "chaîne", "chaînes")}" },
    ).joinToString("  ·  ").ifEmpty { "Aucun contenu trouvé" }
    return when (s.status) {
        SourceState.Status.SYNCING -> "Synchronisation  ·  ${s.progress ?: "connexion…"}" to AuraColors.OnSurfaceMuted
        SourceState.Status.READY -> "Prête  ·  $counts" to AuraColors.AccentBright
        SourceState.Status.ERROR -> "${s.error ?: "Erreur"}${if (s.snapshot != null) "  ·  dernier catalogue conservé" else ""}" to AuraColors.Error
    }
}

/** Dernier arrêt inattendu (diagnostic sur le téléviseur), avec un bouton pour l'effacer. */
@Composable
private fun CrashNotice(buttonModifier: (String) -> Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var report by remember { mutableStateOf(com.aura.tv.data.CrashReport.read(context)) }
    val text = report ?: return
    Column(
        Modifier.fillMaxWidth().padding(top = 24.dp).clip(RoundedCornerShape(AuraTvMetrics.CornerRadius))
            .background(AuraColors.Surface).padding(20.dp).testTag("crashNotice"),
    ) {
        Text("Dernier arrêt inattendu", style = AuraTheme.type.title)
        Spacer(Modifier.height(6.dp))
        Text(
            "Prenez cet encadré en photo pour le diagnostic. Il ne contient ni adresse ni identifiant.",
            style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
        )
        Spacer(Modifier.height(10.dp))
        Text(text.lines().take(6).joinToString("\n"), style = AuraTheme.type.label, color = AuraColors.OnSurface)
        Spacer(Modifier.height(12.dp))
        AuraButton(
            "Effacer",
            onClick = { com.aura.tv.data.CrashReport.clear(context); report = null },
            modifier = buttonModifier("clear").testTag("crashClear"),
        )
    }
}
