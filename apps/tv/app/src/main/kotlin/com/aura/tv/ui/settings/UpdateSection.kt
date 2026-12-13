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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
    data object Installing : UpdateUi
    data class Error(val message: String) : UpdateUi
}

/**
 * Réglages › Mise à jour : vérifie la dernière version publiée, la télécharge, contrôle son
 * empreinte SHA-256 puis la confie à l'installateur d'Android (confirmation à l'écran).
 */
@Composable
fun UpdateSection(
    buttonModifier: (String) -> Modifier,
    manifestUrl: String = BuildConfig.UPDATE_MANIFEST_URL,
    updater: AppUpdater = remember { AppUpdater() },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var ui by remember { mutableStateOf<UpdateUi>(if (manifestUrl.isBlank()) UpdateUi.NotConfigured else UpdateUi.Idle) }
    val install by AppInstaller.status.collectAsState()

    fun check() {
        ui = UpdateUi.Checking
        scope.launch {
            ui = try {
                updater.check(manifestUrl, BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT)?.let { UpdateUi.Available(it) } ?: UpdateUi.UpToDate
            } catch (e: UpdateException) {
                UpdateUi.Error(e.message ?: "Vérification impossible.")
            }
        }
    }

    fun installApk(manifest: UpdateManifest, apk: File) {
        if (!AppInstaller.canInstall(context)) { ui = UpdateUi.NeedsPermission(manifest, apk); return }
        ui = UpdateUi.Installing
        scope.launch {
            runCatching { AppInstaller.install(context, apk) }
                .onFailure { ui = UpdateUi.Error("L'installation n'a pas pu démarrer.") }
        }
    }

    fun download(manifest: UpdateManifest) {
        ui = UpdateUi.Downloading(manifest, 0f)
        AppInstaller.reset()
        scope.launch {
            try {
                val apk = updater.download(manifest, File(context.cacheDir, "updates/aura-${manifest.versionCode}.apk")) { p ->
                    ui = UpdateUi.Downloading(manifest, p)
                }
                installApk(manifest, apk)
            } catch (e: UpdateException) {
                ui = UpdateUi.Error(e.message ?: "Téléchargement impossible.")
            }
        }
    }

    // Vérification discrète à l'ouverture des Réglages.
    LaunchedEffect(manifestUrl) { if (manifestUrl.isNotBlank()) check() }

    Column(Modifier.fillMaxWidth().padding(top = 18.dp).testTag("updates")) {
        Text("Mise à jour", style = AuraTheme.type.headline)
        Text(
            "Version installée : ${BuildConfig.VERSION_NAME}",
            style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(14.dp))
        val failed = install as? AppInstaller.Status.Failed
        val state = if (ui == UpdateUi.Installing && failed != null) UpdateUi.Error(failed.message) else ui
        when (state) {
            UpdateUi.NotConfigured -> Text(
                "Aucun serveur de mises à jour n'est configuré pour cette version d'AURA.",
                style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted, modifier = Modifier.testTag("updateStatus"),
            )
            UpdateUi.Idle, UpdateUi.UpToDate, is UpdateUi.Error, UpdateUi.Checking -> Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                AuraButton(
                    if (state == UpdateUi.Checking) "Recherche…" else "Rechercher une mise à jour",
                    onClick = { if (state != UpdateUi.Checking) check() },
                    icon = AuraIcons.Restart,
                    modifier = buttonModifier("updateCheck").testTag("updateCheck"),
                )
                when (state) {
                    UpdateUi.UpToDate -> StatusText("AURA est à jour.", AuraColors.AccentBright)
                    is UpdateUi.Error -> StatusText(state.message, AuraColors.Error)
                    else -> Unit
                }
            }
            is UpdateUi.Available -> Column {
                StatusText("Version ${state.manifest.versionName} disponible", AuraColors.AccentBright)
                if (state.manifest.notes.isNotBlank()) {
                    Text(
                        state.manifest.notes, style = AuraTheme.type.body, color = AuraColors.OnSurfaceMuted,
                        maxLines = 4, modifier = Modifier.padding(top = 6.dp).widthIn(max = 900.dp),
                    )
                }
                AuraButton(
                    "Télécharger et installer", onClick = { download(state.manifest) }, icon = AuraIcons.Download,
                    modifier = buttonModifier("updateInstall").padding(top = 14.dp).testTag("updateInstall"),
                )
            }
            is UpdateUi.Downloading -> Column(Modifier.widthIn(max = 520.dp)) {
                StatusText(
                    "Téléchargement de la version ${state.manifest.versionName}… ${if (state.manifest.size > 0) "${(state.progress * 100).toInt()} %" else ""}",
                    AuraColors.OnSurface,
                )
                Spacer(Modifier.height(10.dp))
                ProgressLine(state.progress, Modifier.fillMaxWidth(), height = 4.dp, track = AuraColors.SurfaceRaised)
            }
            is UpdateUi.NeedsPermission -> Column {
                StatusText(
                    "Autorisez AURA à installer des applications : l'autorisation est demandée une seule fois par Android.",
                    AuraColors.OnSurface,
                )
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AuraButton("Autoriser", onClick = {
                        if (!AppInstaller.openInstallPermission(context)) {
                            ui = UpdateUi.Error("Ouvrez Paramètres › Applications › Accès spécial › Installer des applis inconnues, puis autorisez AURA.")
                        }
                    }, modifier = buttonModifier("updateAllow").testTag("updateAllow"))
                    AuraButton("Installer", onClick = { installApk(state.manifest, state.apk) }, icon = AuraIcons.Check,
                        modifier = buttonModifier("updateRetryInstall"))
                }
            }
            UpdateUi.Installing -> StatusText(
                if (install == AppInstaller.Status.Installed) "Mise à jour installée." else "Confirmez l'installation sur l'écran du téléviseur. AURA redémarrera ensuite.",
                AuraColors.OnSurface,
            )
        }
    }
}

@Composable
private fun StatusText(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, style = AuraTheme.type.body, color = color, modifier = Modifier.testTag("updateStatus").widthIn(max = 1100.dp))
}
