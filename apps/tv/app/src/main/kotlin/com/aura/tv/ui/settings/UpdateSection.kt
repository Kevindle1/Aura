package com.aura.tv.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.aura.tv.BuildConfig
import com.aura.tv.designsystem.AuraColors
import com.aura.tv.designsystem.AuraIcons
import com.aura.tv.designsystem.AuraTheme
import com.aura.tv.designsystem.components.AuraButton
import com.aura.tv.designsystem.components.ProgressLine
import com.aura.tv.sources.AppUpdater
import com.aura.tv.sources.UpdateException
import com.aura.tv.sources.UpdateManifest
import com.aura.tv.update.AppInstaller
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** État de la section « Mise à jour ». */
sealed interface UpdateUi {
    data object NotConfigured : UpdateUi
    data object Idle : UpdateUi
    data object Checking : UpdateUi
    data object UpToDate : UpdateUi
    data class Available(val manifest: UpdateManifest) : UpdateUi
    data class Downloading(val manifest: UpdateManifest, val progress: Float) : UpdateUi
    data class NeedsPermission(val manifest: UpdateManifest, val apk: File) : UpdateUi
    data class Installing(val manifest: UpdateManifest, val apk: File) : UpdateUi
    data class Error(val message: String) : UpdateUi
}

/**
 * Mise à jour en cours, indépendante de l'écran : quitter Réglages (ou perdre le focus)
 * n'annule ni la vérification, ni le téléchargement, ni l'installation.
 */
object UpdateController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow<UpdateUi>(UpdateUi.Idle)
    val ui: StateFlow<UpdateUi> = _ui.asStateFlow()
    private var job: Job? = null
    private val busy get() = job?.isActive == true

    fun check(updater: AppUpdater, manifestUrl: String) {
        if (manifestUrl.isBlank()) { _ui.value = UpdateUi.NotConfigured; return }
        if (busy) return
        _ui.value = UpdateUi.Checking
        job = scope.launch {
            _ui.value = try {
                updater.check(manifestUrl, BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT)?.let { UpdateUi.Available(it) } ?: UpdateUi.UpToDate
            } catch (e: UpdateException) {
                UpdateUi.Error(e.message ?: "Vérification impossible.")
            }
        }
    }

    fun download(context: Context, updater: AppUpdater, manifest: UpdateManifest) {
        if (busy) return
        val app = context.applicationContext
        _ui.value = UpdateUi.Downloading(manifest, 0f)
        AppInstaller.reset()
        job = scope.launch {
            try {
                val apk = updater.download(manifest, File(app.cacheDir, "updates/aura-${manifest.versionCode}.apk")) { p ->
                    _ui.value = UpdateUi.Downloading(manifest, p)
                }
                install(app, manifest, apk)
            } catch (e: UpdateException) {
                _ui.value = UpdateUi.Error(e.message ?: "Téléchargement impossible.")
            }
        }
    }

    fun install(context: Context, manifest: UpdateManifest, apk: File) {
        val app = context.applicationContext
        if (!AppInstaller.canInstall(app)) { _ui.value = UpdateUi.NeedsPermission(manifest, apk); return }
        _ui.value = UpdateUi.Installing(manifest, apk)
        scope.launch {
            runCatching { AppInstaller.install(app, apk) }
                .onFailure { _ui.value = UpdateUi.Error("L'installation n'a pas pu démarrer.") }
        }
    }

    fun showError(message: String) { _ui.value = UpdateUi.Error(message) }

    /** Tests : repart d'un état neutre. */
    fun reset() { job?.cancel(); _ui.value = UpdateUi.Idle; AppInstaller.reset() }
}

/**
 * Réglages › Mise à jour : vérifie la dernière version publiée, la télécharge, contrôle son
 * empreinte SHA-256 puis la confie à l'installateur d'Android (confirmation à l'écran).
 *
 * Un seul bouton principal, toujours au même endroit : seul son texte change d'une étape à
 * l'autre. Sur un téléviseur, faire disparaître le bouton focalisé renverrait le focus à la
 * barre d'onglets (retour à l'accueil) — défaut constaté sur la Philips en 0.2.3.
 */
@Composable
fun UpdateSection(
    buttonModifier: (String) -> Modifier,
    manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
    updater: AppUpdater = remember { AppUpdater() },
    showTitle: Boolean = true,
) {
    val context = LocalContext.current
    val ui by UpdateController.ui.collectAsState()
    val install by AppInstaller.status.collectAsState()

    // Vérification discrète à l'ouverture des Réglages (sauf mise à jour déjà en cours).
    LaunchedEffect(manifestUrl) {
        val current = UpdateController.ui.value
        if (current is UpdateUi.Idle || current is UpdateUi.UpToDate || current is UpdateUi.Error || current is UpdateUi.NotConfigured) {
            UpdateController.check(updater, manifestUrl)
        }
    }

    val failed = install as? AppInstaller.Status.Failed
    val state = if (ui is UpdateUi.Installing && failed != null) UpdateUi.Error(failed.message) else ui

    Column(Modifier.fillMaxWidth().padding(top = if (showTitle) 18.dp else 0.dp).testTag("updates")) {
        if (showTitle) Text("Mise à jour", style = AuraTheme.type.headline)
        Text(
            "Version installée : ${BuildConfig.VERSION_NAME}",
            style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(14.dp))

        // Message de l'étape en cours.
        when (state) {
            UpdateUi.NotConfigured -> StatusText("Aucun serveur de mises à jour n'est configuré pour cette version d'AURA.", AuraColors.OnSurfaceMuted)
            UpdateUi.UpToDate -> StatusText("AURA est à jour.", AuraColors.AccentBright)
            is UpdateUi.Error -> StatusText(state.message, AuraColors.Error)
            is UpdateUi.Available -> {
                StatusText("Version ${state.manifest.versionName} disponible", AuraColors.AccentBright)
                if (state.manifest.notes.isNotBlank()) {
                    Text(
                        state.manifest.notes, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
                        maxLines = 4, modifier = Modifier.padding(top = 6.dp).widthIn(max = 900.dp),
                    )
                }
            }
            is UpdateUi.Downloading -> Column(Modifier.widthIn(max = 520.dp)) {
                StatusText(
                    "Téléchargement de la version ${state.manifest.versionName}… ${if (state.manifest.size > 0) "${(state.progress * 100).toInt()} %" else ""}",
                    AuraColors.OnSurface,
                )
                Spacer(Modifier.height(10.dp))
                ProgressLine(state.progress, Modifier.fillMaxWidth(), height = 4.dp, track = AuraColors.SurfaceRaised)
            }
            is UpdateUi.NeedsPermission -> StatusText(
                "Autorisez AURA à installer des applications (demandé une seule fois par Android), puis revenez ici et choisissez « Installer ».",
                AuraColors.OnSurface,
            )
            is UpdateUi.Installing -> StatusText(
                if (install == AppInstaller.Status.Installed) "Mise à jour installée." else "Confirmez l'installation sur l'écran du téléviseur. AURA redémarrera ensuite.",
                AuraColors.OnSurface,
            )
            UpdateUi.Idle, UpdateUi.Checking -> Unit
        }

        if (state != UpdateUi.NotConfigured) {
            Row(
                Modifier.padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Bouton principal : même appel quel que soit l'état → le focus reste dessus.
                val (label, tag, icon) = when (state) {
                    is UpdateUi.Available -> Triple("Télécharger et installer", "updateInstall", AuraIcons.Download)
                    is UpdateUi.Downloading -> Triple("Téléchargement… ${(state.progress * 100).toInt()} %", "updateBusy", AuraIcons.Download)
                    is UpdateUi.NeedsPermission -> Triple("Autoriser", "updateAllow", AuraIcons.Check)
                    is UpdateUi.Installing -> Triple("Relancer l'installation", "updateRetryInstall", AuraIcons.Restart)
                    UpdateUi.Checking -> Triple("Recherche…", "updateCheck", AuraIcons.Restart)
                    else -> Triple("Rechercher une mise à jour", "updateCheck", AuraIcons.Restart)
                }
                AuraButton(
                    label,
                    onClick = {
                        when (state) {
                            is UpdateUi.Available -> UpdateController.download(context, updater, state.manifest)
                            is UpdateUi.NeedsPermission -> if (!AppInstaller.openInstallPermission(context)) {
                                UpdateController.showError("Ouvrez Paramètres › Applications › Accès spécial › Installer des applis inconnues, puis autorisez AURA.")
                            }
                            is UpdateUi.Installing -> UpdateController.install(context, state.manifest, state.apk)
                            is UpdateUi.Downloading, UpdateUi.Checking -> Unit
                            else -> UpdateController.check(updater, manifestUrl)
                        }
                    },
                    icon = icon,
                    modifier = buttonModifier("updatePrimary").testTag(tag),
                )
                if (state is UpdateUi.NeedsPermission) {
                    AuraButton(
                        "Installer", onClick = { UpdateController.install(context, state.manifest, state.apk) }, icon = AuraIcons.Download,
                        modifier = buttonModifier("updateInstallNow").testTag("updateInstallNow"),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusText(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, style = AuraTheme.type.body, color = color, modifier = Modifier.testTag("updateStatus").widthIn(max = 1100.dp))
}
