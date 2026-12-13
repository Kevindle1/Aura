package com.aura.tv.data

import android.content.Context
import com.aura.tv.sources.JellyfinConnector
import com.aura.tv.sources.M3uConnector
import com.aura.tv.sources.SourceHttp
import com.aura.tv.sources.SourceManager
import com.aura.tv.sources.SourceType
import com.aura.tv.sources.Vault
import com.aura.tv.sources.XtreamConnector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Gestionnaire de sources commun aux deux builds (dossier privé de l'app, non sauvegardé). */
fun createSourceManager(
    context: Context,
    vault: Vault = KeystoreVault(),
    clock: () -> Long = System::currentTimeMillis,
): SourceManager {
    val http = SourceHttp()
    return SourceManager(
        dir = File(context.filesDir, "sources"),
        vault = vault,
        connectors = listOf(
            M3uConnector(http),
            XtreamConnector(http),
            JellyfinConnector(http, SourceType.JELLYFIN),
            JellyfinConnector(http, SourceType.EMBY),
        ),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        clock = clock,
    ).also { it.start() }
}
