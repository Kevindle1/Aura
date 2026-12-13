package com.aura.tv.data

import com.aura.tv.R
import com.aura.tv.model.CatalogRepository
import com.aura.tv.model.Channel
import com.aura.tv.model.ChannelPlan
import com.aura.tv.model.ChannelPlanEntry
import com.aura.tv.model.Episode
import com.aura.tv.model.FavoritesRepository
import com.aura.tv.model.HomeContent
import com.aura.tv.model.HomeSection
import com.aura.tv.model.HomeSectionKind
import com.aura.tv.model.HomeTile
import com.aura.tv.model.ImageRef
import com.aura.tv.model.MediaId
import com.aura.tv.model.MediaItem
import com.aura.tv.model.Movie
import com.aura.tv.model.Platform
import com.aura.tv.model.platformsSection
import com.aura.tv.model.discoveryRows
import com.aura.tv.model.ProgressRepository
import com.aura.tv.model.Program
import com.aura.tv.model.Season
import com.aura.tv.model.Series
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.text.Normalizer

/**
 * CATALOGUE DE DÉMONSTRATION — build « demo » uniquement.
 *
 * Images et titres : films ouverts de la Blender Foundation / Blender Studio (CC-BY),
 * voir scripts/demo-assets/README.md. Les chaînes et la grille de programmes sont FICTIVES.
 * Les plateformes associées aux titres sont FICTIVES (ces films ne sont pas sur ces services).
 * Tous les contenus pointent vers le même flux de démonstration (Big Buck Bunny).
 */
class DemoCatalog(
    private val progress: ProgressRepository,
    private val favorites: FavoritesRepository,
    private val clock: () -> Long = System::currentTimeMillis,
) : CatalogRepository {

    override val isDemo: Boolean = true

    private fun res(id: Int) = ImageRef.Resource(id)
    private val blender = "Film ouvert © Blender Foundation · studio.blender.org · CC BY — contenu de démonstration"

    val movies: List<Movie> = listOf(
        Movie(MediaId("demo:movie:spring"), "Spring", 2019, 8, listOf("Animation", "Fantastique"),
            "Une jeune bergère et son chien affrontent d'anciens esprits de la forêt pour que le printemps revienne enfin.",
            listOf("Andy Goralczyk"), emptyList(), res(R.drawable.demo_poster_spring), res(R.drawable.demo_backdrop_spring),
            audioLanguages = listOf("Sans dialogue"), quality = "4K", attribution = blender, platforms = listOf(Platform.NETFLIX)),
        Movie(MediaId("demo:movie:cosmos"), "Cosmos Laundromat", 2015, 12, listOf("Animation", "Science-fiction"),
            "Sur une île désolée, Franck, un mouton désabusé, rencontre Victor, un vendeur excentrique qui lui promet une vie nouvelle.",
            listOf("Mathieu Auvray"), listOf("Pierre Bokma", "Reinout Scholten van Aschat"),
            res(R.drawable.demo_poster_cosmos), res(R.drawable.demo_backdrop_cosmos),
            audioLanguages = listOf("Anglais"), subtitleLanguages = listOf("Français"), quality = "HD", attribution = blender, platforms = listOf(Platform.PRIME_VIDEO, Platform.HBO_MAX)),
        Movie(MediaId("demo:movie:wingit"), "Wing It!", 2023, 4, listOf("Animation", "Comédie"),
            "Un chat et un chien décident de construire une fusée dans une vieille grange. Que pourrait-il bien arriver ?",
            listOf("Rik Schutte"), emptyList(), res(R.drawable.demo_poster_wingit), res(R.drawable.demo_backdrop_wingit),
            quality = "4K", attribution = blender, platforms = listOf(Platform.DISNEY_PLUS)),
        Movie(MediaId("demo:movie:charge"), "Charge", 2022, 4, listOf("Action", "Animation"),
            "Dans un monde à court d'énergie, un vieil homme tente un coup audacieux dans une usine gardée par des robots.",
            listOf("Hjalti Hjálmarsson"), emptyList(), res(R.drawable.demo_poster_charge), res(R.drawable.demo_backdrop_charge),
            quality = "4K", attribution = blender, platforms = listOf(Platform.NETFLIX, Platform.PARAMOUNT_PLUS)),
        Movie(MediaId("demo:movie:singularity"), "Singularity", 2025, 6, listOf("Science-fiction", "Animation"),
            "Aux confins de l'espace, une rencontre inattendue bouleverse l'équilibre d'un monde de glace et de lumière.",
            listOf("Blender Studio"), emptyList(), res(R.drawable.demo_poster_singularity), res(R.drawable.demo_backdrop_singularity),
            quality = "4K", attribution = blender, platforms = listOf(Platform.APPLE_TV, Platform.PRIME_VIDEO)),
        Movie(MediaId("demo:movie:bbb"), "Big Buck Bunny", 2008, 10, listOf("Animation", "Comédie"),
            "Un lapin géant au grand cœur décide de donner une leçon aux trois rongeurs farceurs qui gâchent sa journée.",
            listOf("Sacha Goedegebure"), emptyList(), res(R.drawable.demo_poster_bbb), res(R.drawable.demo_backdrop_bbb),
            audioLanguages = listOf("Sans dialogue"), quality = "HD", attribution = blender, platforms = listOf(Platform.DISNEY_PLUS, Platform.CANAL_PLUS)),
        Movie(MediaId("demo:movie:overgrown"), "Overgrown", 2025, 5, listOf("Fantastique", "Animation"),
            "Quand la nature reprend ses droits, même les objets oubliés trouvent une nouvelle vie.",
            listOf("Blender Studio"), emptyList(), res(R.drawable.demo_poster_overgrown), res(R.drawable.demo_backdrop_overgrown),
            attribution = blender, platforms = listOf(Platform.APPLE_TV)),
        Movie(MediaId("demo:movie:glasshalf"), "Glass Half", 2015, 3, listOf("Comédie"),
            "Dans une galerie d'art, deux visiteurs aux goûts radicalement opposés s'affrontent devant chaque tableau.",
            listOf("Beorn Leonard"), emptyList(), res(R.drawable.demo_poster_glasshalf), res(R.drawable.demo_backdrop_glasshalf),
            attribution = blender, platforms = listOf(Platform.CANAL_PLUS, Platform.PARAMOUNT_PLUS)),
        Movie(MediaId("demo:movie:dweebs"), "The Daily Dweebs", 2017, 3, listOf("Comédie", "Animation"),
            "La vie trépidante d'un petit chien qui ne pense qu'à une seule chose : sa gamelle.",
            listOf("Hjalti Hjálmarsson"), emptyList(), res(R.drawable.demo_poster_dweebs), res(R.drawable.demo_backdrop_dweebs),
            attribution = blender, platforms = listOf(Platform.DISNEY_PLUS)),
        // Sans affiche : démontre l'affiche typographique de secours (métadonnées absentes).
        Movie(MediaId("demo:movie:hero"), "Hero", 2018, 4, listOf("Action"),
            "Une course-poursuite dessinée image par image, entre science-fiction et bande dessinée.",
            listOf("Daniel Martínez Lara"), emptyList(), null, res(R.drawable.demo_backdrop_hero), attribution = blender, platforms = listOf(Platform.HBO_MAX, Platform.NETFLIX)),
        Movie(MediaId("demo:movie:coffeerun"), "Coffee Run", 2020, 3, listOf("Animation", "Drame"),
            "Portée par la caféine, une jeune femme traverse à toute allure les souvenirs de sa vie.",
            listOf("Hjalti Hjálmarsson"), emptyList(), null, res(R.drawable.demo_backdrop_coffeerun), attribution = blender, platforms = listOf(Platform.CANAL_PLUS, Platform.APPLE_TV)),
        Movie(MediaId("demo:movie:spritefright"), "Sprite Fright", 2021, 10, listOf("Comédie", "Horreur"),
            "Des adolescents bruyants dérangent une forêt habitée par de mignons esprits… pas si mignons que ça.",
            listOf("Matthew Luhn"), emptyList(), null, res(R.drawable.demo_backdrop_spritefright), quality = "4K", attribution = blender, platforms = listOf(Platform.NETFLIX, Platform.HBO_MAX)),
    )

    private fun episodes(seriesId: MediaId, vararg spec: Triple<String, String, Pair<Int, Int>>): List<Episode> =
        spec.mapIndexed { i, (title, synopsis, extra) ->
            Episode(MediaId("${seriesId.value}:s1e${i + 1}"), seriesId, 1, i + 1, title, synopsis, extra.first, res(extra.second))
        }

    val series: List<Series> = run {
        val caminandes = MediaId("demo:series:caminandes")
        val agent = MediaId("demo:series:agent327")
        listOf(
            Series(caminandes, "Caminandes", 2013, 2016, listOf("Animation", "Comédie"),
                "Les aventures de Koro, un lama de Patagonie bien décidé à atteindre l'herbe toujours plus verte de l'autre côté.",
                listOf("Pablo Vazquez"), emptyList(), res(R.drawable.demo_poster_caminandes), res(R.drawable.demo_backdrop_caminandes),
                listOf(Season(1, episodes(caminandes,
                    Triple("Llama Drama", "Koro tente de traverser une route de Patagonie. Rien ne se passe comme prévu.", 2 to R.drawable.demo_still_caminandes_1),
                    Triple("Gran Dillama", "Une clôture électrique sépare Koro d'un pâturage appétissant.", 3 to R.drawable.demo_still_caminandes_2),
                    Triple("Llamigos", "En plein hiver, Koro croise Oti, un pingouin bien décidé à garder ses baies.", 3 to R.drawable.demo_still_caminandes_3),
                ))),
                attribution = blender, platforms = listOf(Platform.PRIME_VIDEO, Platform.DISNEY_PLUS)),
            Series(agent, "Agent 327", 2017, null, listOf("Action", "Espionnage"),
                "Agent 327, l'espion le plus discret des Pays-Bas, reprend du service. Épisodes 2 et 3 : fictifs, créés pour la démonstration.",
                listOf("Colin Levy", "Hjalti Hjálmarsson"), emptyList(), res(R.drawable.demo_poster_agent), res(R.drawable.demo_backdrop_agent),
                listOf(Season(1, episodes(agent,
                    Triple("Opération Barbershop", "Une banale visite chez le barbier tourne à l'affrontement.", 4 to R.drawable.demo_still_agent_1),
                    Triple("Le repaire", "Épisode fictif créé pour la démonstration d'AURA.", 22 to R.drawable.demo_still_agent_2),
                    Triple("Nuit noire", "Épisode fictif créé pour la démonstration d'AURA.", 24 to R.drawable.demo_still_agent_3),
                ))),
                attribution = blender, platforms = listOf(Platform.NETFLIX, Platform.CANAL_PLUS, Platform.PARAMOUNT_PLUS)),
        )
    }

    private val allEpisodes: List<Episode> get() = series.flatMap { s -> s.seasons.flatMap { it.episodes } }

    /**
     * Chaînes : vrais noms et numéros du plan Freebox officiel (hors applications et mosaïques).
     * La grille de programmes est FICTIVE (titres des films de démonstration) et tous les flux
     * pointent vers la vidéo de démonstration.
     */
    private val channelSkeleton by lazy {
        ChannelPlan.free().entries.filter { it.kind == ChannelPlanEntry.Kind.Channel }.sortedBy { it.number }
    }

    override suspend fun channels(): List<Channel> {
        val now = clock()
        val slot = 30 * 60_000L
        val base = now - now % slot
        val films = movies.filter { it.backdrop != null }
        return channelSkeleton.map { entry ->
            val n = entry.number
            val programs = (-2..10).map { k ->
                val film = films[(n * 3 + k + 7) % films.size]
                val start = base + k * slot - (n % 3) * 10 * 60_000L
                Program(film.title, start, start + slot, "Programme fictif de démonstration. ${film.synopsis}", film.backdrop)
            }
            Channel(MediaId("demo:channel:$n"), n, entry.name, entry.universe, logo = null, programs = programs)
        }
    }

    override fun home(): Flow<HomeContent> = combine(progress.observeAll(), favorites.observe()) { progressMap, favs ->
        val channels = channels()
        val all: List<MediaItem> = movies + series

        val resume = progressMap.values.filter { it.isResumable }.sortedByDescending { it.updatedAtMillis }.mapNotNull { p ->
            movies.firstOrNull { it.id == p.mediaId }?.let { HomeTile.Resume(it, null, p) }
                ?: allEpisodes.firstOrNull { it.id == p.mediaId }?.let { ep ->
                    series.firstOrNull { it.id == ep.seriesId }?.let { HomeTile.Resume(it, ep, p) }
                }
        }
        val seriesInProgress = series.filter { s -> s.seasons.any { season -> season.episodes.any { progressMap[it.id] != null } } }

        HomeContent(
            featured = listOf(movies.first { it.id.value == "demo:movie:cosmos" }),
            isDemo = true,
            sections = listOf(
                HomeSection(HomeSectionKind.LIVE, "Chaînes", channels.map { HomeTile.Live(it) }),
                HomeSection(HomeSectionKind.CONTINUE_WATCHING, "Reprendre la lecture", resume),
            ) + discoveryRows(all, progressMap, favs, seriesOf = { id -> allEpisodes.firstOrNull { it.id == id }?.seriesId }) + listOf(
                platformsSection(all),
                HomeSection(HomeSectionKind.RECENTLY_ADDED, "Derniers ajouts", movies.sortedByDescending { it.year }.take(8).map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.SERIES_IN_PROGRESS, "Séries en cours", seriesInProgress.map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.FAVORITES, "Ma liste", all.filter { it.id in favs }.map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.MY_MOVIES, "Mes films", movies.sortedBy { it.title }.map { HomeTile.Poster(it) }),
                HomeSection(HomeSectionKind.MY_SERIES, "Mes séries", series.map { HomeTile.Poster(it) }),
            ),
        )
    }

    override suspend fun movies(): List<Movie> = movies
    override suspend fun series(): List<Series> = series
    override suspend fun movie(id: MediaId): Movie? = movies.firstOrNull { it.id == id }
    override suspend fun seriesById(id: MediaId): Series? = series.firstOrNull { it.id == id }
    override suspend fun episode(id: MediaId): Episode? = allEpisodes.firstOrNull { it.id == id }

    override suspend fun search(query: String): List<MediaItem> {
        val q = query.normalized()
        return (movies + series).filter { item ->
            item.title.normalized().contains(q) || item.genres.any { it.normalized().contains(q) }
        }
    }

    override suspend fun playbackUri(id: MediaId): String? = DEMO_STREAM

    private fun String.normalized() =
        Normalizer.normalize(this, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase().trim()

    companion object {
        /** Big Buck Bunny (CC-BY, Blender Foundation), MP4 H.264 1080p, pistes audio MP3 + AC-3. */
        const val DEMO_STREAM = "https://huggingface.co/ligeng-dev/Big-Buck-Bunny/resolve/main/Big%20Buck%20Bunny/Big%20Buck%20Bunny.mp4"
    }
}
