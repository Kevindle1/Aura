package com.aura.tv.sources

import com.aura.tv.model.HomeSectionKind
import com.aura.tv.model.HomeTile
import com.aura.tv.model.InMemoryFavoritesRepository
import com.aura.tv.model.InMemoryProgressRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CatalogFilterTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun splitsQualityAndLanguageTags() {
        assertEquals("Dune" to listOf("4K", "VOSTFR"), Versions.split("Dune 4K [VOSTFR]"))
        assertEquals("Dune" to listOf("FHD", "MULTI"), Versions.split("Dune (FHD MULTI)"))
        assertEquals("Dune" to listOf("4K"), Versions.split("4K - Dune"))
        assertEquals("Le Grand Bleu" to emptyList<String>(), Versions.split("Le Grand Bleu"))
        assertEquals("HD" to emptyList<String>(), Versions.split("HD")) // jamais de titre vide
        assertEquals("Mission (2023)" to emptyList<String>(), Versions.split("Mission (2023)"))
        assertEquals("FR", CatalogFilter.prefixOf("FR | SPORTS"))
        assertEquals("AR", CatalogFilter.prefixOf("[AR] Films"))
        assertNull(CatalogFilter.prefixOf("Sports"))
    }

    private suspend fun catalog(prefs: CatalogPrefs, scope: kotlinx.coroutines.CoroutineScope): SourcesCatalog {
        val snap = SourceSnapshot(
            "src", 0,
            channels = listOf(
                SChannel("1", "TF1", group = "FR | GÉNÉRALISTES", locator = "a"),
                SChannel("2", "Al Jazeera", group = "AR | NEWS", locator = "b"),
                SChannel("3", "beIN Sports 1", group = "FR | SPORTS", locator = "c"),
            ),
            movies = listOf(
                SMovie("m1", "Dune", 2021, group = "FR | FILMS", locator = "m1"),
                SMovie("m2", "Dune 4K", 2021, group = "FR | FILMS 4K", locator = "m2", synopsis = "Paul Atreides…"),
                SMovie("m3", "Dune [VOSTFR]", 2021, group = "AR | FILMS", locator = "m3"),
                SMovie("m4", "Dune", 1984, group = "FR | FILMS", locator = "m4"),
            ),
        )
        val manager = SourceManager(tmp.root, TestVault(), listOf(StaticConnector(snap)), scope, { 0 }, { "src" })
        manager.load()
        manager.add(SourceDraft(SourceType.M3U, "Test", "http://x"))
        return SourcesCatalog(manager, InMemoryProgressRepository(), InMemoryFavoritesRepository(), com.aura.tv.model.ChannelPlan.free(), prefs = prefs)
    }

    @Test fun duplicatesMergedIntoVersions() = runTest {
        val c = catalog(CatalogPrefs(tmp.root.resolve("prefs.json")), backgroundScope)
        val movies = c.movies()
        assertEquals(2, movies.size) // Dune 2021 (3 versions) + Dune 1984
        val dune = movies.first { it.year == 2021 }
        assertEquals(listOf("Standard", "VOSTFR", "4K"), dune.versions.map { it.label }) // 4K en dernier : débit
        assertEquals("Paul Atreides…", dune.synopsis)
        assertEquals("m1", c.playbackUri(dune.id))
        assertEquals("m2", c.playbackUri(dune.versions[2].id))
        assertEquals(dune, c.movie(dune.versions[2].id)) // reprise d'une autre version → même fiche
    }

    @Test fun hiddenGroupsAndCountriesSurviveRestart() = runTest {
        val file = tmp.root.resolve("prefs.json")
        val prefs = CatalogPrefs(file)
        val c = catalog(prefs, backgroundScope)
        val groups = c.groups()
        assertEquals(listOf("Généralistes", "News", "Sports"), groups.filter { it.kind == GroupKind.LIVE }.map { it.label })
        assertEquals(setOf("FR", "AR"), groups.mapNotNull { it.prefix }.toSet())

        prefs.togglePrefix("AR")
        assertEquals(listOf("tf1", "bein sports 1"), c.channels().map { it.name.lowercase() })
        assertEquals(listOf("Standard", "4K"), c.movies().first { it.year == 2021 }.versions.map { it.label })

        prefs.toggleGroup(groupKey(GroupKind.MOVIE, "FR | FILMS"))
        val left = c.movies()
        assertEquals(1, left.size)
        assertEquals("m2", c.playbackUri(left.single().id)) // seule la 4K reste : elle devient la version principale
        assertTrue(left.single().versions.isEmpty())

        val reread = CatalogPrefs(file).state.value
        assertEquals(setOf("AR"), reread.hiddenPrefixes)
        prefs.showEverything()
        assertEquals(3, c.channels().size)
    }

    @Test fun favoriteChannelsLeadTheLiveRow() = runTest {
        val prefs = CatalogPrefs(tmp.root.resolve("prefs.json"))
        val c = catalog(prefs, backgroundScope)
        val sport = c.channels().first { it.name.startsWith("beIN") }
        prefs.toggleFavoriteChannel(sport.id.value)
        val live = c.home().first().sections.first { it.kind == HomeSectionKind.LIVE }.tiles.filterIsInstance<HomeTile.Live>()
        assertEquals(sport.id, live.first().channel.id)
    }
}
