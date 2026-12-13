package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformTest {
    private fun movie(id: String, year: Int, vararg p: Platform, genres: List<String> = listOf("Drame")) =
        Movie(MediaId(id), id, year, 90, genres, "", emptyList(), emptyList(), null, ImageRef.Url("b"), platforms = p.toList())

    private val movies = listOf(
        movie("a", 2020, Platform.NETFLIX),
        movie("b", 2024, Platform.NETFLIX, Platform.PRIME_VIDEO),
        movie("c", 2010, Platform.DISNEY_PLUS),
        movie("d", 2022),
    )

    @Test
    fun `platform page only shows that platform`() {
        val page = platformHome(Platform.NETFLIX, movies, emptyList(), isDemo = false)
        assertEquals("b", page.featured.single().id.value)
        val ids = page.sections.flatMap { it.tiles }.map { it.key }.toSet()
        assertEquals(setOf("a", "b"), ids)
        assertTrue(page.sections.none { it.kind == HomeSectionKind.ON_PLATFORM })
    }

    @Test
    fun `full catalogue lists everything with one row per platform`() {
        val page = platformHome(null, movies, emptyList(), isDemo = false)
        val films = page.sections.first { it.kind == HomeSectionKind.MY_MOVIES }
        assertEquals(4, films.tiles.size)
        assertEquals(listOf("platform:netflix", "platform:prime", "platform:disney"),
            page.sections.filter { it.kind == HomeSectionKind.ON_PLATFORM }.map { it.id })
        assertEquals(page.sections.size, page.sections.map { it.id }.toSet().size)
    }

    @Test
    fun `home platform row starts with AURA then present platforms`() {
        val row = platformsSection(movies)
        assertEquals(listOf("platform:aura", "platform:netflix", "platform:prime", "platform:disney"), row.tiles.map { it.key })
    }
}
