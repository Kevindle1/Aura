package com.aura.tv.ui.player

import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.MediaId
import com.aura.tv.model.currentProgram

/** Ce que le lecteur affiche du contenu en cours. Ne contient jamais l'URL du flux. */
data class PlayerInfo(val title: String, val overline: String?, val isLive: Boolean, val isDemo: Boolean)

suspend fun resolvePlayerInfo(catalog: CatalogRepository, id: MediaId): PlayerInfo? {
    catalog.movie(id)?.let { return PlayerInfo(it.title, it.year.takeIf { y -> y > 0 }?.toString().orEmpty(), isLive = false, isDemo = catalog.isDemo) }
    catalog.episode(id)?.let { ep ->
        val series = catalog.seriesById(ep.seriesId)
        return PlayerInfo(
            title = ep.title,
            overline = listOfNotNull(series?.title, ep.code).joinToString("  ·  "),
            isLive = false,
            isDemo = catalog.isDemo,
        )
    }
    catalog.channels().firstOrNull { it.id == id }?.let { ch ->
        val program = ch.currentProgram(System.currentTimeMillis())
        return PlayerInfo(program?.title ?: ch.name, "${ch.number}  ·  ${ch.name}", isLive = true, isDemo = catalog.isDemo)
    }
    return null
}
