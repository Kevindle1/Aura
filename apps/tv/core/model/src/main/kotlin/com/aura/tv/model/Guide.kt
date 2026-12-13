package com.aura.tv.model

/**
 * Fenêtre temporelle du guide des programmes en grille : toutes les rangées partagent
 * la même heure de début, qui avance ou recule par demi-heures quand le focus sort de l'écran.
 */
data class GuideWindow(val startMillis: Long, val minutes: Int, val minStart: Long, val maxStart: Long) {
    val endMillis: Long get() = startMillis + minutes * MINUTE

    /**
     * Fenêtre déplacée par demi-heures pour que [program] soit entièrement visible
     * (ou au moins son début, s'il dure plus longtemps que la fenêtre).
     */
    fun follow(program: Program): GuideWindow {
        val span = minutes * MINUTE
        val target = when {
            program.startMillis < startMillis -> floorSlot(program.startMillis)
            program.endMillis > endMillis ->
                minOf(ceilSlot(program.endMillis) - span, floorSlot(program.startMillis))
            else -> return this
        }
        return copy(startMillis = target.coerceIn(minStart, maxOf(minStart, maxStart)))
    }

    companion object {
        const val MINUTE = 60_000L
        const val SLOT = 30 * MINUTE

        fun floorSlot(t: Long): Long = t - Math.floorMod(t, SLOT)
        fun ceilSlot(t: Long): Long = floorSlot(t + SLOT - 1)

        /** Fenêtre initiale : demi-heure en cours ; défilement limité aux programmes connus. */
        fun around(now: Long, minutes: Int, channels: List<Channel>): GuideWindow {
            val start = floorSlot(now)
            val earliest = channels.flatMap { it.programs }.minOfOrNull { it.startMillis } ?: start
            val latest = channels.flatMap { it.programs }.maxOfOrNull { it.endMillis } ?: (start + minutes * MINUTE)
            return GuideWindow(
                startMillis = start,
                minutes = minutes,
                minStart = maxOf(floorSlot(earliest), start - SLOT),
                maxStart = floorSlot(latest - minutes * MINUTE + SLOT - 1),
            )
        }
    }
}

/** Programme à la position horaire [atMillis] sur une chaîne (ou le plus proche). */
fun Channel.programAt(atMillis: Long): Program? =
    programs.firstOrNull { atMillis in it.startMillis until it.endMillis }
        ?: programs.minByOrNull { minOf(kotlin.math.abs(it.startMillis - atMillis), kotlin.math.abs(it.endMillis - atMillis)) }
