package com.aura.tv.ui.common

import com.aura.tv.model.Channel
import com.aura.tv.model.Formatting
import com.aura.tv.model.HomeTile
import com.aura.tv.model.ImageRef
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.Series
import com.aura.tv.model.currentProgram
import java.time.Instant
import java.time.ZoneId

/** Informations affichées dans le panneau « immersif » pour l'élément focalisé. */
data class FocusInfo(
    val key: String,
    val overline: String?,
    val title: String,
    val meta: String,
    val synopsis: String,
    val backdrop: ImageRef?,
    /** Halo de couleur (ARGB) derrière l'information : couleur signature d'une plateforme. */
    val tint: Long? = null,
)

fun MediaItem.metaLine(): String = when (this) {
    is Movie -> listOfNotNull(year.takeIf { it > 0 }?.toString(), genres.take(2).joinToString(", ").ifEmpty { null }, Formatting.duration(durationMinutes).ifEmpty { null }, quality)
        .joinToString("  ·  ")
    // Années et saisons inconnues tant que la source ne les a pas fournies (épisodes chargés à l'ouverture).
    is Series -> listOfNotNull(
        firstYear.takeIf { it > 0 }?.let { Formatting.years(it, lastYear) },
        genres.take(2).joinToString(", ").ifEmpty { null },
        seasons.size.takeIf { it > 0 }?.let(Formatting::seasons),
    )
        .joinToString("  ·  ")
}

fun localTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val t = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
    return Formatting.hourMinute(t.hour * 60 + t.minute)
}

fun MediaItem.toFocusInfo(overline: String? = null) =
    FocusInfo(id.value, overline, title, metaLine(), synopsis, backdrop)

fun Channel.toFocusInfo(now: Long): FocusInfo {
    val p = currentProgram(now)
    return FocusInfo(
        key = id.value,
        overline = "$number  ·  $name",
        title = p?.title ?: name,
        meta = p?.let { "${localTime(it.startMillis)} – ${localTime(it.endMillis)}  ·  En direct" } ?: "En direct",
        synopsis = p?.synopsis.orEmpty(),
        backdrop = p?.image,
    )
}

fun HomeTile.toFocusInfo(now: Long): FocusInfo = when (this) {
    is HomeTile.Poster -> item.toFocusInfo()
    is HomeTile.PlatformEntry -> FocusInfo(
        key = key,
        overline = if (platform == null) "AURA" else "Plateforme",
        title = platform?.label ?: "Catalogue complet",
        meta = listOf(
            if (count > 1) "$count titres" else "$count titre",
            platform?.let { "films et séries disponibles sur ${it.label}" } ?: "toutes plateformes et sources confondues",
        ).joinToString("  ·  "),
        synopsis = "",
        backdrop = cover,
        tint = platform?.signature,
    )
    is HomeTile.Live -> channel.toFocusInfo(now)
    is HomeTile.Resume -> {
        val ep = episode
        FocusInfo(
            key = key,
            overline = if (ep != null) ep.code else "Reprendre",
            title = item.title,
            meta = listOfNotNull(ep?.title, Formatting.remaining(progress.remainingMillis)).joinToString("  ·  "),
            synopsis = ep?.synopsis ?: item.synopsis,
            backdrop = item.backdrop,
        )
    }
}
