package com.aura.tv.model

/** Année la plus récente d'un titre (sortie d'un film, dernière saison d'une série). */
val MediaItem.latestYear: Int
    get() = when (this) {
        is Movie -> year
        is Series -> lastYear ?: firstYear
    }

/**
 * Contenu d'une page plateforme, ou du catalogue complet AURA si [platform] est nul.
 * Mise en page commune avec l'accueil : à la une, puis rangées.
 */
fun platformHome(platform: Platform?, movies: List<Movie>, series: List<Series>, isDemo: Boolean): HomeContent {
    val m = movies.onPlatform(platform)
    val s = series.onPlatform(platform)
    val all: List<MediaItem> = m + s
    val featured = all.filter { it.backdrop != null }.sortedByDescending { it.latestYear }.take(1)
    val poster = { item: MediaItem -> HomeTile.Poster(item) }

    val sections = buildList {
        add(HomeSection(HomeSectionKind.RECENTLY_ADDED, "Nouveautés", all.sortedByDescending { it.latestYear }.take(10).map(poster)))
        add(HomeSection(HomeSectionKind.MY_MOVIES, "Films", m.sortedBy { it.title }.map(poster)))
        add(HomeSection(HomeSectionKind.MY_SERIES, "Séries", s.sortedBy { it.title }.map(poster)))
        if (platform == null) {
            Platform.entries.forEach { p ->
                val onP = all.onPlatform(p)
                if (onP.isNotEmpty()) add(HomeSection(HomeSectionKind.ON_PLATFORM, "Sur ${p.label}", onP.map(poster), id = "platform:${p.id}"))
            }
        }
        all.flatMap { it.genres }.groupingBy { it }.eachCount()
            .filter { it.value >= 2 }
            .entries.sortedByDescending { it.value }
            .forEach { (genre, _) ->
                add(HomeSection(HomeSectionKind.GENRE, genre, all.filter { genre in it.genres }.map(poster), id = "genre:$genre"))
            }
    }.filter { it.tiles.isNotEmpty() }

    return HomeContent(featured = featured, sections = sections, isDemo = isDemo)
}

/** Rangée de l'accueil : la carte AURA puis les plateformes présentes dans le catalogue. */
fun platformsSection(items: List<MediaItem>): HomeSection {
    fun entry(platform: Platform?): HomeTile.PlatformEntry {
        val onP = items.onPlatform(platform)
        val cover = onP.filter { it.backdrop != null }.maxByOrNull { it.latestYear }?.backdrop
        return HomeTile.PlatformEntry(platform, cover, onP.size)
    }
    val present = Platform.entries.filter { p -> items.any { p in it.platforms } }
    return HomeSection(HomeSectionKind.PLATFORMS, "Plateformes", listOf(entry(null)) + present.map(::entry))
}
