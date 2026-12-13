package com.aura.tv.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dernier arrêt inattendu de l'application, affiché dans Réglages pour diagnostiquer sur le téléviseur
 * (sans câble ni outil de développement).
 *
 * Confidentialité : seuls le type d'erreur et les emplacements dans le code sont gardés. Jamais le
 * message de l'erreur, qui peut contenir une adresse de serveur ou un identifiant. Rien n'est envoyé.
 */
object CrashReport {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val file = File(context.filesDir, FILE)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file.writeText(describe(error, System.currentTimeMillis(), Runtime.getRuntime().maxMemory())) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Résumé lisible : « 13/12 16:10 · OutOfMemoryError · mémoire 256 Mo » puis les emplacements. */
    fun describe(error: Throwable, nowMillis: Long, maxMemory: Long): String {
        val chain = generateSequence(error) { it.cause }.take(4).map { it.javaClass.simpleName.ifEmpty { it.javaClass.name } }.toList()
        val frames = error.stackTrace.take(8).joinToString("\n") { "${it.className}.${it.methodName}:${it.lineNumber}" }
        val date = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(nowMillis))
        return "$date · ${chain.joinToString(" ← ")} · mémoire ${maxMemory / (1024 * 1024)} Mo\n$frames"
    }

    fun read(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) { File(context.filesDir, FILE).delete() }
}
