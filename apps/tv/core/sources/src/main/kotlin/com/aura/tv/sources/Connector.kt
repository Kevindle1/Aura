package com.aura.tv.sources

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/** Résultat de la connexion initiale : configuration (non secrète) + secrets à chiffrer. */
data class Connected(val config: SourceConfig, val secrets: SourceSecrets)

/**
 * Connecteur d'un type de source. Les connecteurs lisent le catalogue du serveur de l'utilisateur ;
 * ils ne transmettent rien à un tiers et ne contournent aucune protection (pas de DRM, pas d'usurpation
 * d'appareil). La lecture vidéo se fait directement entre le téléviseur et le serveur de la source.
 */
interface SourceConnector {
    val type: SourceType

    /** Valide la saisie et ouvre la session (ex. Jellyfin : échange le mot de passe contre un jeton). */
    suspend fun connect(id: String, draft: SourceDraft, nowMillis: Long): Connected

    /**
     * Télécharge le catalogue complet. Le guide des programmes en fait partie, sauf si le contexte
     * porte [DeferGuide] : il est alors chargé à part, par [guide].
     */
    suspend fun fetch(config: SourceConfig, secrets: SourceSecrets, nowMillis: Long): SourceSnapshot

    /** Guide des programmes seul (par clé de chaîne), ou null si la source n'en a pas. */
    suspend fun guide(config: SourceConfig, secrets: SourceSecrets, snapshot: SourceSnapshot, nowMillis: Long): Map<String, List<SProgram>>? = null

    /** Épisodes d'une série chargés à la demande (sources où ils ne sont pas dans le catalogue). */
    suspend fun episodes(config: SourceConfig, secrets: SourceSecrets, series: SSeries): List<SEpisode> =
        series.episodes.orEmpty()

    /** Catégories du serveur, pour choisir ce qui est importé ; `null` si la source ne le permet pas. */
    suspend fun categories(config: SourceConfig, secrets: SourceSecrets): List<RemoteCategory>? = null

    /** Adresse de lecture, construite au moment de jouer. Ne jamais la journaliser. */
    fun streamUrl(config: SourceConfig, secrets: SourceSecrets, locator: String): String

    companion object {
        /** Fenêtre de guide conservée : 6 h passées, 3 jours à venir. */
        const val EPG_PAST_MS = 6 * 3_600_000L
        const val EPG_FUTURE_MS = 72 * 3_600_000L

        /** Durée maximale de lecture d'un guide : au-delà, on garde le catalogue sans guide. */
        const val EPG_MAX_MS = 6 * 60_000L
    }
}

/**
 * Limites du guide selon la taille de l'abonnement : un fournisseur à 20 000 chaînes sur 3 jours
 * dépasserait la mémoire du téléviseur et fermerait l'application.
 */
data class GuideLimits(val pastMs: Long, val futureMs: Long, val maxPrograms: Int, val maxDescription: Int) {
    companion object {
        fun forChannels(count: Int) = when {
            count <= 500 -> GuideLimits(SourceConnector.EPG_PAST_MS, SourceConnector.EPG_FUTURE_MS, 100_000, 600)
            count <= 3_000 -> GuideLimits(3 * 3_600_000L, 24 * 3_600_000L, 100_000, 300)
            else -> GuideLimits(2 * 3_600_000L, 12 * 3_600_000L, 100_000, 200)
        }
    }

    fun parse(reader: java.io.Reader, now: Long, wanted: (String, List<String>) -> Boolean): Xmltv.Guide =
        Xmltv.parse(reader, now - pastMs, now + futureMs, maxDescription, maxPrograms, wanted)
}

/**
 * Lit un guide sans jamais fermer l'application : toute erreur, manque de mémoire compris,
 * donne un guide vide (le catalogue reste utilisable).
 */
inline fun <T> guideOrEmpty(block: () -> Map<String, T>): Map<String, T> = try {
    block()
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    emptyMap()
} catch (e: OutOfMemoryError) {
    emptyMap()
}

/**
 * Indique au connecteur de ne pas lire le guide pendant [SourceConnector.fetch] : à l'ajout d'une
 * source, les guides de plusieurs centaines de Mo de certains fournisseurs bloqueraient l'écran.
 */
object DeferGuide : AbstractCoroutineContextElement(DeferGuideKey)

object DeferGuideKey : CoroutineContext.Key<DeferGuide>

suspend fun guideDeferred(): Boolean = coroutineContext[DeferGuideKey] != null

/**
 * Flux de guide : annonce les Mo lus (« Guide des programmes : 45 Mo ») et s'interrompt après
 * [maxMillis] (IOException, traitée comme un guide indisponible).
 */
class GuideStream(
    private val input: InputStream,
    private val report: (String) -> Unit,
    private val maxMillis: Long = SourceConnector.EPG_MAX_MS,
    private val clock: () -> Long = System::currentTimeMillis,
) : FilterInputStream(input) {
    private val deadline = clock() + maxMillis
    private var bytes = 0L
    private var lastMb = -1L

    private fun count(n: Int) {
        if (n <= 0) return
        bytes += n
        val mb = bytes / (1024 * 1024)
        if (mb != lastMb && mb % 2 == 0L) { lastMb = mb; report("Guide des programmes : $mb Mo") }
        if (clock() > deadline) throw IOException("Guide trop long à lire")
    }

    override fun read(): Int = super.read().also { if (it >= 0) count(1) }
    override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also(::count)
}

fun requireName(draft: SourceDraft): String =
    draft.name.trim().ifEmpty { throw SourceException(SourceException.Kind.INVALID_INPUT, "Donnez un nom à la source.") }

fun requireCredentials(draft: SourceDraft) {
    if (draft.username.isBlank()) throw SourceException(SourceException.Kind.INVALID_INPUT, "Saisissez l'identifiant.")
    if (draft.password.isEmpty()) throw SourceException(SourceException.Kind.INVALID_INPUT, "Saisissez le mot de passe.")
}
