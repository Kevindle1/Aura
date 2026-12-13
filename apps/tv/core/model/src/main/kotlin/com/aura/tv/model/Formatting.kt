package com.aura.tv.model

/** Formats d'affichage en français. Centralisés pour être testés et réutilisés. */
object Formatting {

    /** 166 → « 2 h 46 », 52 → « 52 min ». */
    fun duration(minutes: Int): String = when {
        minutes <= 0 -> ""
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
    }

    /** Temps restant : « 1 h 12 restantes », « 8 min restantes », « Moins d'une minute ». */
    fun remaining(millis: Long): String {
        val minutes = (millis / 60_000).toInt()
        return when {
            minutes < 1 -> "Moins d'une minute"
            minutes < 60 -> "$minutes min restantes"
            else -> "${duration(minutes)} restantes"
        }
    }

    /** Horloge de lecteur : 754_000 → « 12:34 », 4_354_000 → « 1:12:34 ». */
    fun clock(millis: Long): String {
        val total = (millis.coerceAtLeast(0) / 1000)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** Heure EPG locale « 20:45 » à partir de minutes depuis minuit (évite la dépendance au fuseau dans le modèle). */
    fun hourMinute(minutesOfDay: Int): String = "%02d:%02d".format((minutesOfDay / 60) % 24, minutesOfDay % 60)

    fun years(first: Int, last: Int?): String = when (last) {
        null -> "$first –"
        first -> "$first"
        else -> "$first – $last"
    }

    fun seasons(count: Int): String = if (count > 1) "$count saisons" else "1 saison"
}
