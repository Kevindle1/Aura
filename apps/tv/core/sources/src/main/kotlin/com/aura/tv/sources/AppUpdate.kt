package com.aura.tv.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Description d'une version publiée (`update.json`, à côté de l'APK) :
 * ```
 * {"versionCode": 3, "versionName": "0.3.0", "apkUrl": "https://…/aura-tv-prod.apk",
 *  "sha256": "…", "size": 3007029, "notes": "Nouveautés…"}
 * ```
 */
@Serializable
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long = 0,
    val notes: String = "",
    val minSdk: Int = 0,
)

class UpdateException(message: String) : Exception(message)

/**
 * Vérification et téléchargement des mises à jour d'AURA.
 *
 * Sécurité : HTTPS obligatoire (manifeste et APK), empreinte SHA-256 vérifiée avant toute
 * installation ; Android refuse en plus toute mise à jour signée par une autre clé.
 * Aucune donnée de l'utilisateur n'est envoyée : simple lecture d'un fichier public.
 */
class AppUpdater(
    private val http: SourceHttp = SourceHttp(),
    /** Tests uniquement (serveur local sans TLS). */
    private val requireHttps: Boolean = true,
) {

    /** Version plus récente que [currentVersionCode], ou `null` si l'app est à jour. */
    suspend fun check(manifestUrl: String, currentVersionCode: Int, sdkInt: Int = Int.MAX_VALUE): UpdateManifest? {
        val url = httpsUrl(manifestUrl)
        val manifest = try {
            http.get(url) { stream -> http.json.decodeFromString(UpdateManifest.serializer(), stream.readBytes().decodeToString()) }
        } catch (e: SourceException) {
            throw UpdateException(
                if (e.kind == SourceException.Kind.NOT_FOUND) "Aucune version publiée pour l'instant." else "Serveur de mises à jour injoignable.",
            )
        } catch (e: kotlinx.serialization.SerializationException) {
            throw UpdateException("Fichier de version illisible.")
        } catch (e: IllegalArgumentException) {
            throw UpdateException("Fichier de version illisible.")
        }
        if (manifest.sha256.length != 64 || manifest.sha256.any { it !in "0123456789abcdefABCDEF" }) {
            throw UpdateException("Fichier de version incomplet (empreinte SHA-256 absente).")
        }
        httpsUrl(manifest.apkUrl)
        if (manifest.minSdk > sdkInt) throw UpdateException("La version ${manifest.versionName} n'est pas compatible avec ce téléviseur.")
        return manifest.takeIf { it.versionCode > currentVersionCode }
    }

    /** Télécharge l'APK dans [dest] et vérifie son empreinte ; [onProgress] reçoit 0..1 (si la taille est connue). */
    suspend fun download(manifest: UpdateManifest, dest: File, onProgress: (Float) -> Unit = {}): File {
        val url = httpsUrl(manifest.apkUrl)
        val tmp = File(dest.parentFile, dest.name + ".part")
        dest.parentFile?.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            http.get(url) { input ->
                tmp.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        total += n
                        if (manifest.size > 0) onProgress((total.toFloat() / manifest.size).coerceIn(0f, 1f))
                    }
                }
            }
        } catch (e: SourceException) {
            tmp.delete()
            throw UpdateException("Téléchargement interrompu. Réessayez.")
        }
        coroutineContext.ensureActive()
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actual.equals(manifest.sha256, ignoreCase = true)) {
            tmp.delete()
            throw UpdateException("Fichier corrompu ou modifié (empreinte différente) : installation refusée.")
        }
        withContext(Dispatchers.IO) { if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() } }
        onProgress(1f)
        return dest
    }

    private fun httpsUrl(raw: String) = raw.trim().toHttpUrlOrNull()?.takeIf { it.isHttps || !requireHttps }
        ?: throw UpdateException("Adresse de mise à jour invalide (HTTPS obligatoire).")
}
