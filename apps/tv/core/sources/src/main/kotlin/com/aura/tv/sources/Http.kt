package com.aura.tv.sources

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeToSequence
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.io.PushbackInputStream
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

/**
 * Accès réseau des connecteurs.
 *
 * Règle de sécurité : aucune URL n'est journalisée ni recopiée dans un message d'erreur,
 * car les URL de sources embarquent souvent identifiant et mot de passe (Xtream, playlists).
 */
class SourceHttp(client: OkHttpClient? = null) {

    val client: OkHttpClient = client ?: OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    suspend fun <T> get(url: HttpUrl, headers: Headers = Headers.headersOf(), body: (InputStream) -> T): T =
        execute(Request.Builder().url(url).headers(headers).header("User-Agent", USER_AGENT).build(), body)

    suspend fun getJson(url: HttpUrl, headers: Headers = Headers.headersOf()): JsonElement =
        get(url, headers) { stream -> parseJson(stream) }

    /**
     * Tableau JSON lu élément par élément : un catalogue Xtream de 100 000 films n'est jamais
     * chargé d'un bloc en mémoire (texte + arbre JSON dépasseraient la mémoire d'un téléviseur).
     */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    suspend fun <T> getJsonArray(url: HttpUrl, headers: Headers = Headers.headersOf(), map: (JsonObject) -> T?): List<T> =
        get(url, headers) { stream ->
            val result = ArrayList<T>()
            try {
                val buffered = java.io.BufferedInputStream(stream)
                buffered.mark(64)
                // Certains serveurs renvoient {} ou une erreur au lieu d'un tableau vide.
                var first: Int
                do { first = buffered.read() } while (first != -1 && first.toChar().isWhitespace())
                if (first != '['.code) return@get result
                buffered.reset()
                json.decodeToSequence(buffered, JsonElement.serializer(), DecodeSequenceMode.ARRAY_WRAPPED).forEach { e ->
                    (e as? JsonObject)?.let(map)?.let(result::add)
                }
            } catch (e: kotlinx.serialization.SerializationException) {
                throw SourceException(SourceException.Kind.BAD_FORMAT, "Réponse illisible du serveur (JSON attendu).", e)
            } catch (e: IllegalArgumentException) {
                throw SourceException(SourceException.Kind.BAD_FORMAT, "Réponse illisible du serveur (JSON attendu).", e)
            }
            result
        }

    suspend fun postJson(url: HttpUrl, payload: String, headers: Headers): JsonElement =
        execute(
            Request.Builder().url(url).headers(headers).header("User-Agent", USER_AGENT)
                .post(payload.toRequestBody("application/json".toMediaType())).build(),
        ) { parseJson(it) }

    private fun parseJson(stream: InputStream): JsonElement = try {
        json.parseToJsonElement(stream.bufferedReader().readText())
    } catch (e: Exception) {
        throw SourceException(SourceException.Kind.BAD_FORMAT, "Réponse illisible du serveur (JSON attendu).", e)
    }

    private suspend fun <T> execute(request: Request, body: (InputStream) -> T): T = withContext(Dispatchers.IO) {
        val response: Response = try {
            client.newCall(request).execute()
        } catch (e: UnknownHostException) {
            throw SourceException(SourceException.Kind.UNREACHABLE, "Serveur introuvable. Vérifiez l'adresse.", e)
        } catch (e: IOException) {
            throw SourceException(SourceException.Kind.UNREACHABLE, "Serveur injoignable. Vérifiez l'adresse et votre connexion.", e)
        }
        response.use { r ->
            when {
                r.code == 401 || r.code == 403 ->
                    throw SourceException(SourceException.Kind.UNAUTHORIZED, "Accès refusé : identifiant ou mot de passe incorrect.")
                r.code == 404 ->
                    throw SourceException(SourceException.Kind.NOT_FOUND, "Adresse introuvable sur le serveur (erreur 404).")
                !r.isSuccessful ->
                    throw SourceException(SourceException.Kind.SERVER, "Le serveur a répondu par une erreur ${r.code}.")
            }
            try {
                body(maybeGunzip(r.body.byteStream()))
            } catch (e: SourceException) {
                throw e
            } catch (e: IOException) {
                throw SourceException(SourceException.Kind.UNREACHABLE, "Connexion interrompue pendant le téléchargement.", e)
            }
        }
    }

    companion object {
        const val USER_AGENT = "AURA-TV/0.1 (Android TV)"

        /** Fichiers « .xml.gz » servis sans en-tête Content-Encoding : décompression selon l'octet magique. */
        fun maybeGunzip(input: InputStream): InputStream {
            val pb = PushbackInputStream(input, 2)
            val b1 = pb.read()
            val b2 = pb.read()
            if (b2 != -1) pb.unread(b2)
            if (b1 != -1) pb.unread(b1)
            return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(pb) else pb
        }

        /** Valide et normalise une adresse saisie à la télécommande (ajoute http:// si absent). */
        fun parseUserUrl(raw: String): HttpUrl {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) throw SourceException(SourceException.Kind.INVALID_INPUT, "Saisissez une adresse.")
            val withScheme = if (trimmed.contains("://")) trimmed else "http://$trimmed"
            return withScheme.toHttpUrlOrNull()
                ?: throw SourceException(SourceException.Kind.INVALID_INPUT, "Adresse invalide. Exemple : http://exemple.fr:8080")
        }
    }
}
