package com.aura.tv.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationsTest {
    private fun movie(id: String, title: String, year: Int = 2020, genres: List<String> = listOf("Action"), cast: List<String> = emptyList()) =
        Movie(MediaId(id), title, year, 100, genres, "", emptyList(), cast, null, null)

    private fun seen(vararg ids: String, completed: Boolean = true) = ids.withIndex().associate { (i, id) ->
        MediaId(id) to WatchProgress(MediaId(id), if (completed) 99_000 else 30 * 60_000L, 100_000.takeIf { completed }?.toLong() ?: 100 * 60_000L, i.toLong())
    }

    @Test fun sagaKeysReadNumbersRomanAndOrdinals() {
        assertEquals(Recommendations.SagaKey("shrek", 2), Recommendations.sagaKey("Shrek 2"))
        assertEquals(Recommendations.SagaKey("shrek", 1), Recommendations.sagaKey("Shrek"))
        assertEquals(Recommendations.SagaKey("rocky", 4), Recommendations.sagaKey("Rocky IV (1985)"))
        assertEquals(Recommendations.SagaKey("toy story", 3), Recommendations.sagaKey("Toy Story 3 [VOSTFR]"))
        assertEquals(Recommendations.SagaKey("dune", 2), Recommendations.sagaKey("Dune : Deuxième partie"))
        assertEquals(Recommendations.SagaKey("dune", 1), Recommendations.sagaKey("Dune"))
    }

    @Test fun afterOneAndTwoTheThirdComesFirst() {
        val all = listOf(
            movie("a", "Comédie sans rapport", genres = listOf("Comédie")),
            movie("s1", "Les Gardiens", 2014), movie("s2", "Les Gardiens 2", 2017), movie("s3", "Les Gardiens 3", 2023),
            movie("x", "Autre film d'action"),
        )
        val picks = Recommendations.forYou(all, seen("s1", "s2"), emptySet())
        assertEquals("s3", picks.first().item.id.value)
        assertEquals(Recommendations.Reason.SAGA_NEXT, picks.first().reason)
        assertFalse("déjà vus : jamais proposés", picks.any { it.item.id.value in setOf("s1", "s2") })
    }

    @Test fun sharedActorsRankAboveSharedGenre() {
        val all = listOf(
            movie("seen", "Vu", cast = listOf("Léa Seydoux")),
            movie("genre", "Même genre", year = 2024),
            movie("actor", "Même actrice", year = 2001, genres = listOf("Drame"), cast = listOf("Lea Seydoux")),
        )
        val picks = Recommendations.forYou(all, seen("seen"), emptySet())
        assertEquals(listOf("actor", "genre"), picks.map { it.item.id.value })
        assertEquals(Recommendations.Reason.SAME_CAST, picks.first().reason)
        val actor = Recommendations.withActor(all + movie("actor2", "Encore elle", cast = listOf("Léa Seydoux")), seen("seen"), emptySet())
        assertEquals("Léa Seydoux", actor?.first)
        assertEquals(2, actor?.second?.size)
    }

    @Test fun episodesCountForTheirSeriesAndEmptyHistoryGivesNothing() {
        val show = Series(MediaId("show"), "Série", 2020, null, listOf("Drame"), "", emptyList(), listOf("X"), null, null, emptyList())
        val other = movie("m", "Drame aussi", genres = listOf("Drame"))
        assertTrue(Recommendations.forYou(listOf(show, other), emptyMap(), emptySet()).isEmpty())
        val picks = Recommendations.forYou(listOf(show, other), seen("show:e1", completed = false), emptySet(), seriesOf = { if (it.value.startsWith("show:")) MediaId("show") else null })
        assertEquals(listOf("m"), picks.map { it.item.id.value })
        assertNull(Recommendations.withActor(listOf(show, other), emptyMap(), emptySet()))
    }
}
