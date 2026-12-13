package com.aura.tv.sources

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Contrôle parental : les contenus adultes des sources (catégories « Adultes », « XXX », « +18 »…,
 * ou signalés par le fournisseur) sont **masqués par défaut**. Pour les afficher, il faut créer un
 * code à 4 chiffres puis le saisir ; le déverrouillage dure jusqu'au verrouillage manuel ou au
 * redémarrage de l'application.
 *
 * Le code n'est jamais stocké en clair : empreinte PBKDF2-HMAC-SHA256 salée. Après 5 erreurs,
 * attente de 30 s avant un nouvel essai.
 */
class Parental(
    private val file: File,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Serializable
    private data class Stored(val salt: String, val hash: String, val iterations: Int)

    enum class Result { OK, WRONG, LOCKED_OUT, INVALID }

    private val json = Json { ignoreUnknownKeys = true }
    private var stored: Stored? = runCatching {
        if (file.exists()) json.decodeFromString(Stored.serializer(), file.readText()) else null
    }.getOrNull()

    private val _unlocked = MutableStateFlow(false)
    /** Vrai : contenus adultes visibles (session en cours). */
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    private val _hasPin = MutableStateFlow(stored != null)
    val hasPin: StateFlow<Boolean> = _hasPin.asStateFlow()

    private var failures = 0
    private var lockedUntil = 0L

    /** Secondes d'attente restantes avant un nouvel essai (0 = essai possible). */
    fun waitSeconds(): Int = ((lockedUntil - clock()).coerceAtLeast(0) / 1000).toInt()

    /** Crée ou remplace le code. Remplacer exige l'ancien code. */
    @Synchronized
    fun setPin(newPin: String, currentPin: String? = null): Result {
        if (!isValidPin(newPin)) return Result.INVALID
        if (stored != null) {
            val check = verify(currentPin ?: return Result.WRONG)
            if (check != Result.OK) return check
        }
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val s = Stored(b64(salt), b64(hash(newPin, salt, ITERATIONS)), ITERATIONS)
        atomicWrite(file, json.encodeToString(Stored.serializer(), s))
        stored = s
        _hasPin.value = true
        return Result.OK
    }

    @Synchronized
    fun unlock(pin: String): Result = verify(pin).also { if (it == Result.OK) _unlocked.value = true }

    fun lock() { _unlocked.value = false }

    @Synchronized
    private fun verify(pin: String): Result {
        val s = stored ?: return Result.WRONG
        if (clock() < lockedUntil) return Result.LOCKED_OUT
        val ok = isValidPin(pin) &&
            MessageDigest.isEqual(hash(pin, unb64(s.salt), s.iterations), unb64(s.hash))
        if (ok) { failures = 0; return Result.OK }
        failures++
        if (failures >= MAX_FAILURES) { failures = 0; lockedUntil = clock() + LOCKOUT_MS }
        return Result.WRONG
    }

    companion object {
        const val PIN_LENGTH = 4
        const val MAX_FAILURES = 5
        const val LOCKOUT_MS = 30_000L
        private const val ITERATIONS = 60_000

        fun isValidPin(pin: String) = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

        private fun hash(pin: String, salt: ByteArray, iterations: Int): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, 256)).encoded

        private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
        private fun unb64(s: String) = Base64.getDecoder().decode(s)

        private val ADULT = Regex(
            """\b(adult[eo]?s?|xxx+|porn\w*|erotic\w*|erotique\w*|hentai|playboy|hustler|brazzers|dorcel|private\s*tv|redlight|for\s*adults|pour\s*adultes)\b|(^|\W)(\+\s?18|18\s?\+|-18|x{3})(\W|$)""",
            RegexOption.IGNORE_CASE,
        )

        /** Détection d'une catégorie, d'un genre ou d'un nom de chaîne « adulte ». */
        fun isAdultLabel(text: String): Boolean {
            if (text.isBlank()) return false
            val plain = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            return ADULT.containsMatchIn(plain)
        }
    }
}
