package com.aura.tv.sources

import java.text.NumberFormat
import java.util.Locale
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext

/**
 * Avancement d'une synchronisation (« Films : 42 000 »), transmis par le contexte de coroutine :
 * les connecteurs l'annoncent sans dépendre de l'interface. Jamais d'URL ni d'identifiant dedans.
 */
class SyncProgress(val report: (String) -> Unit) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<SyncProgress>
}

/** Fonction d'annonce de la synchronisation en cours (sans effet hors synchronisation). */
suspend fun progressReporter(): (String) -> Unit = coroutineContext[SyncProgress]?.report ?: {}

/** Compte des éléments lus et l'annonce toutes les [step] unités. */
class ProgressCounter(private val report: (String) -> Unit, private val label: String, private val step: Int = 2_000) {
    var count = 0
        private set

    fun tick() {
        count++
        if (count % step == 0) report("$label : ${format(count)}")
    }

    fun done() { if (count > 0) report("$label : ${format(count)}") }

    companion object {
        fun format(n: Int): String = NumberFormat.getIntegerInstance(Locale.FRANCE).format(n)
    }
}
