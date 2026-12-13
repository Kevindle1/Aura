package com.aura.tv.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.aura.tv.BuildConfig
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
import com.aura.tv.ui.common.EntryFocus
import com.aura.tv.ui.common.rememberEntryFocus
import com.aura.tv.ui.intro.IntroPlayer
import com.aura.tv.ui.intro.IntroPrefs
import com.aura.tv.ui.intro.IntroSound
import com.aura.tv.ui.shell.LocalAllowFocusGrab
import com.aura.tv.ui.shell.TopBarHeight
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale

/** Rubriques des Réglages, dans l'ordre du menu. */
enum class SettingsSection(val label: String, val title: String, val description: String) {
    SOURCES("Sources", "Sources", "Vos chaînes, films et séries viennent de vos propres sources. AURA ne fournit ni n'héberge aucun contenu."),
    PROFILES("Profils", "Profils", "Chaque personne du foyer a sa progression et sa liste. « Qui regarde ? » s'affiche au lancement."),
    CATALOG("Catalogue", "Catalogue", "Ce qui apparaît dans AURA et comment les chaînes sont numérotées."),
    PARENTAL("Contrôle parental", "Contrôle parental", "Les contenus adultes sont masqués tant qu'aucun code n'est saisi."),
    SOUND("Ouverture et son", "Ouverture et son", "L'animation et le son joués au lancement d'AURA."),
    UPDATE("Mise à jour", "Mise à jour", "Nouvelles versions d'AURA, installées depuis ce téléviseur."),
    ABOUT("À propos", "À propos", "Version, confidentialité et diagnostic."),
    ;

    val icon: ImageVector get() = when (this) {
        SOURCES -> AuraIcons.Layers
        PROFILES -> AuraIcons.Person
        CATALOG -> AuraIcons.Grid
        PARENTAL -> AuraIcons.Lock
        SOUND -> AuraIcons.Audio
        UPDATE -> AuraIcons.Download
        ABOUT -> AuraIcons.Info
    }
}

/**
 * Réglages en deux volets, comme sur les interfaces TV de référence : menu des rubriques à gauche
 * (la rubrique suit le focus), contenu à droite. Droite / gauche passent d'un volet à l'autre.
 */
@Composable
fun SettingsScreen(navigator: AuraNavigator) {
    val container = LocalAppContainer.current
    val manager = container.sources
    val sources by (manager?.sources ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SourceState>()) }).collectAsState()
    val entry = rememberEntryFocus("settings", LocalAllowFocusGrab.current)
    var section by rememberSaveable { mutableStateOf(SettingsSection.SOURCES) }
    val sections = SettingsSection.entries.filter { (it != SettingsSection.PARENTAL || container.parental != null) && (it != SettingsSection.PROFILES || container.household != null) }
    val context = LocalContext.current
    val introPrefs = remember { IntroPrefs(context) }
    var introSound by remember { mutableStateOf(introPrefs.sound) }
    var introEnabled by remember { mutableStateOf(introPrefs.enabled) }
    val previewPrefs = remember { com.aura.tv.ui.common.PreviewPrefs(context) }
    var previewEnabled by remember { mutableStateOf(previewPrefs.enabled) }
    val hasPin = container.parental?.hasPin?.collectAsState()?.value ?: false
    val unlocked = container.parental?.unlocked?.collectAsState()?.value ?: false
    val profileState = container.household?.store?.state?.collectAsState()?.value

    fun subtitle(s: SettingsSection): String = when (s) {
        SettingsSection.SOURCES -> when (sources.size) { 0 -> "Aucune source"; 1 -> "1 source"; else -> "${sources.size} sources" }
        SettingsSection.PROFILES -> profileState?.let { "${it.profiles.size} profil${if (it.profiles.size > 1) "s" else ""} · ${it.active.name}" } ?: ""
        SettingsSection.CATALOG -> "Catégories, aperçu vidéo"
        SettingsSection.PARENTAL -> when { unlocked -> "Déverrouillé"; hasPin -> "Code actif"; else -> "Aucun code" }
        SettingsSection.SOUND -> if (introEnabled) "Son : ${introSound.label}" else "Animation désactivée"
        SettingsSection.UPDATE -> "Version ${BuildConfig.VERSION_NAME}"
        SettingsSection.ABOUT -> "AURA TV"
    }

    Row(Modifier.fillMaxSize().padding(top = TopBarHeight + 12.dp).testTag("settingsRoot")) {
        // Menu des rubriques.
        Column(
            Modifier.width(360.dp).fillMaxHeight().padding(start = AuraTvMetrics.SafeHorizontal, end = 20.dp, top = 8.dp)
                .focusRestorer(),
        ) {
            Text("Réglages", style = AuraTheme.type.headline, modifier = Modifier.padding(start = 14.dp, bottom = 14.dp))
            sections.forEach { s ->
                with(entry) {
                    SettingsNavItem(
                        section = s,
                        subtitle = subtitle(s),
                        selected = s == section,
                        onSelect = { section = s },
                        modifier = (if (s == section) Modifier.focusRequester(entry.default) else Modifier)
                            .remembered("nav:${s.name}"),
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 24.dp).background(AuraColors.SurfaceRaised))
        // Contenu de la rubrique. Coupé sous la barre du haut.
        LazyColumn(
            Modifier.weight(1f).fillMaxHeight().clipToBounds().testTag("settings"),
            contentPadding = PaddingValues(start = 40.dp, end = AuraTvMetrics.SafeHorizontal, top = 20.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "header:${section.name}") {
                Column(Modifier.padding(bottom = 6.dp)) {
                    Text(section.title, style = AuraTheme.type.headline, modifier = Modifier.testTag("settingsTitle"))
                    Text(section.description, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp))
                }
            }
            when (section) {
                SettingsSection.SOURCES -> sourcesSection(sources, entry, navigator, onSync = { manager?.syncInBackground(it) })
                SettingsSection.PROFILES -> container.household?.let { household ->
                    item(key = "profiles") {
                        ProfilesSection(household, buttonModifier = { key -> with(entry) { Modifier.remembered("profiles:$key") } })
                    }
                }
                SettingsSection.CATALOG -> item(key = "catalog") {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        SettingsCard("Catégories et pays", "Masquez des pays ou des catégories entières pour garder un catalogue lisible.") {
                            if (sources.isNotEmpty() && container.catalogPrefs != null) {
                                with(entry) {
                                    AuraButton("Gérer les catégories", onClick = navigator.openCategories, icon = AuraIcons.Grid,
                                        modifier = Modifier.remembered("categories").testTag("openCategories"))
                                }
                            } else {
                                Text("Ajoutez d'abord une source.", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
                            }
                        }
                        SettingsCard("Aperçu vidéo", "Après 3 secondes sur un film ou une chaîne de l'accueil, sa vidéo s'anime en fond, sans le son. Désactivez-le si la connexion est limitée.") {
                            with(entry) {
                                AuraButton(
                                    if (previewEnabled) "Activé" else "Désactivé",
                                    onClick = { previewEnabled = !previewEnabled; previewPrefs.enabled = previewEnabled },
                                    icon = if (previewEnabled) AuraIcons.Check else null,
                                    modifier = Modifier.remembered("previewToggle").testTag("previewToggle"),
                                )
                            }
                        }
                        SettingsCard("Numérotation des chaînes", "Plan utilisé : ${container.channelPlan.source}. Les chaînes absentes du plan sont numérotées à partir de 1000.")
                    }
                }
                SettingsSection.PARENTAL -> container.parental?.let { parental ->
                    item(key = "parental") {
                        SettingsCard {
                            ParentalSection(parental, buttonModifier = { key -> with(entry) { Modifier.remembered("parental:$key") } }, showTitle = false)
                        }
                    }
                }
                SettingsSection.SOUND -> item(key = "sound") {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        SettingsCard("Son d'ouverture", "Choisissez le son ; il est joué une fois pour l'écouter.") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                IntroSound.entries.forEach { sound ->
                                    with(entry) {
                                        OptionTile(
                                            title = sound.label,
                                            description = sound.description,
                                            selected = sound == introSound,
                                            onClick = {
                                                introSound = sound; introPrefs.sound = sound
                                                IntroPlayer.play(context, sound)
                                            },
                                            modifier = Modifier.fillMaxWidth().remembered("sound:${sound.name}").testTag("introSound_${sound.name}"),
                                        )
                                    }
                                }
                            }
                        }
                        SettingsCard("Animation d'ouverture", "Le logo AURA s'anime au lancement. Une touche de la télécommande la passe.") {
                            with(entry) {
                                AuraButton(
                                    if (introEnabled) "Activée" else "Désactivée",
                                    onClick = { introEnabled = !introEnabled; introPrefs.enabled = introEnabled },
                                    icon = if (introEnabled) AuraIcons.Check else null,
                                    modifier = Modifier.remembered("introToggle").testTag("introToggle"),
                                )
                            }
                        }
                    }
                }
                SettingsSection.UPDATE -> item(key = "update") {
                    SettingsCard {
                        UpdateSection(buttonModifier = { key -> with(entry) { Modifier.remembered("update:$key") } }, showTitle = false)
                    }
                }
                SettingsSection.ABOUT -> item(key = "about") {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        SettingsCard {
                            Text("AURA", style = AuraTheme.type.display)
                            Text("Version ${BuildConfig.VERSION_NAME}", style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                "AURA lit vos propres sources (M3U, Xtream Codes, Jellyfin, Emby). Il ne fournit, n'héberge ni ne redistribue aucun contenu.",
                                style = AuraTheme.type.body,
                            )
                        }
                        SettingsCard("Confidentialité", "Vos identifiants sont chiffrés sur ce téléviseur et ne servent qu'à joindre vos serveurs. Rien n'est envoyé à AURA.")
                        CrashNotice(buttonModifier = { key -> with(entry) { Modifier.remembered("crash:$key") } })
                    }
                }
            }
        }
    }
}

/** Rubrique « Sources » : bouton d'ajout puis une carte par source. */
private fun androidx.compose.foundation.lazy.LazyListScope.sourcesSection(
    sources: List<SourceState>,
    entry: EntryFocus,
    navigator: AuraNavigator,
    onSync: (String) -> Unit,
) {
    item(key = "add") {
        with(entry) {
            AuraButton(
                "Ajouter une source",
                onClick = navigator.openAddSource,
                icon = AuraIcons.Plus,
                modifier = Modifier.remembered("add").testTag("addSource"),
            )
        }
    }
    if (sources.isEmpty()) {
        item(key = "empty") {
            SettingsCard(
                "Aucune source pour l'instant",
                "Ajoutez une playlist M3U, un serveur Xtream Codes, Jellyfin ou Emby : le direct, le guide, les films et les séries apparaîtront dans AURA.",
                modifier = Modifier.testTag("noSources"),
            )
        }
    }
    items(sources, key = { it.config.id }) { s ->
        SourceCard(s, onSync = { onSync(s.config.id) }, onChoose = { navigator.openImport(s.config.id) }, buttonModifier = { key -> with(entry) { Modifier.remembered("${s.config.id}:$key") } })
    }
}

@Composable
private fun SourceCard(state: SourceState, onSync: () -> Unit, onChoose: () -> Unit, buttonModifier: (String) -> Modifier) {
    val manager = LocalAppContainer.current.sources
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    SourceRow(
        state = state,
        confirmingDelete = confirm,
        onSync = onSync,
        onChoose = onChoose,
        onDelete = {
            if (confirm) { confirm = false; scope.launch { manager?.remove(state.config.id) } } else confirm = true
        },
        buttonModifier = buttonModifier,
    )
}

/** Entrée du menu : pictogramme, nom de la rubrique et état en un coup d'œil. */
@Composable
private fun SettingsNavItem(section: SettingsSection, subtitle: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        onClick = onSelect,
        modifier = modifier.fillMaxWidth().height(54.dp)
            .onFocusChanged { if (it.isFocused) onSelect() }
            .testTag("settingsNav_${section.name}"),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) AuraColors.Surface else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (selected) AuraColors.OnSurface else AuraColors.OnSurface.copy(alpha = 0.78f),
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (selected) AuraColors.Accent else AuraColors.SurfaceRaised),
                contentAlignment = Alignment.Center,
            ) {
                Icon(section.icon, contentDescription = null, tint = AuraColors.OnSurface, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                SingleLineText(section.label, style = AuraTheme.type.title.copy(fontSize = AuraTheme.type.title.fontSize * 0.92f), color = LocalContentColor.current)
                SingleLineText(subtitle, style = AuraTheme.type.label, color = LocalContentColor.current.copy(alpha = 0.7f))
            }
            if (selected) Icon(AuraIcons.Chevron, contentDescription = null, tint = LocalContentColor.current.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
        }
    }
}

/** Carte de réglage : titre, explication, puis les commandes. */
@Composable
fun SettingsCard(
    title: String? = null,
    description: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AuraColors.Surface).padding(horizontal = 28.dp, vertical = 24.dp),
    ) {
        if (title != null) Text(title, style = AuraTheme.type.title)
        if (description != null) {
            Text(description, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp))
        }
        if (title != null || description != null) Spacer(Modifier.height(16.dp))
        content()
    }
}

/** Choix exclusif présenté en tuile (ex. son d'ouverture). */
@Composable
private fun OptionTile(title: String, description: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.height(64.dp),
        shape = ClickableSurfaceDefaults.shape(shape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) AuraColors.Accent else AuraColors.SurfaceRaised,
            contentColor = AuraColors.OnSurface,
            focusedContainerColor = AuraColors.OnSurface,
            focusedContentColor = AuraColors.Background,
        ),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = AuraTheme.type.title, color = LocalContentColor.current, modifier = Modifier.width(130.dp))
            Text(description, style = AuraTheme.type.body, color = LocalContentColor.current.copy(alpha = 0.75f), maxLines = 1, modifier = Modifier.weight(1f))
            if (selected) Icon(AuraIcons.Check, contentDescription = "Choisi", tint = LocalContentColor.current, modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
private fun SourceRow(
    state: SourceState,
    confirmingDelete: Boolean,
    onSync: () -> Unit,
    onChoose: () -> Unit,
    onDelete: () -> Unit,
    buttonModifier: (String) -> Modifier,
) {
    val c = state.config
    var focused by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) AuraColors.SurfaceRaised else AuraColors.Surface)
            .onFocusChanged { focused = it.hasFocus }
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .testTag("source_${c.id}"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(c.type)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                SingleLineText(c.name, style = AuraTheme.type.title)
                SingleLineText(
                    listOfNotNull(c.type.label, serverLabel(c.serverUrl), "non chiffrée (HTTP)".takeIf { c.serverUrl.startsWith("http://") })
                        .joinToString("  ·  "),
                    style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        val (status, color) = statusLine(state)
        Text(status, style = AuraTheme.type.body, color = color, maxLines = 2, modifier = Modifier.testTag("status_${c.id}"))
        state.snapshot?.notes.orEmpty().forEach { note ->
            Text(note, style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp).testTag("note_${c.id}"))
        }
        // État du catalogue construit à partir des sources (gros abonnements : préparation, ou erreur).
        val catalog = LocalAppContainer.current.catalog as? com.aura.tv.sources.SourcesCatalog
        when (val index = catalog?.indexState?.collectAsState()?.value) {
            is com.aura.tv.sources.SourcesCatalog.IndexState.Building ->
                Text("Préparation du catalogue sur ce téléviseur…", style = AuraTheme.type.label, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp))
            is com.aura.tv.sources.SourcesCatalog.IndexState.Failed ->
                Text(index.message, style = AuraTheme.type.label, color = AuraColors.Error, modifier = Modifier.padding(top = 6.dp).testTag("indexError"))
            else -> Unit
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.focusRestorer(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AuraButton(
                if (state.status == SourceState.Status.SYNCING) "Synchronisation…" else "Synchroniser",
                onClick = onSync,
                icon = AuraIcons.Restart,
                modifier = buttonModifier("sync").testTag("sync_${c.id}"),
            )
            // Façon OCTO+ : ne télécharger que les catégories utiles (serveurs Xtream).
            if (c.type == SourceType.XTREAM) {
                AuraButton(
                    if (c.selection == null) "Choisir les catégories" else "Catégories choisies",
                    onClick = onChoose,
                    icon = AuraIcons.Grid,
                    modifier = buttonModifier("choose").testTag("choose_${c.id}"),
                )
            }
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
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(AuraColors.Surface).padding(horizontal = 28.dp, vertical = 24.dp).testTag("crashNotice"),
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
