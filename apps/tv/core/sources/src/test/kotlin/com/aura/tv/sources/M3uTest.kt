package com.aura.tv.sources

import org.junit.Assert.assertEquals
import org.junit.Test

class M3uTest {
    private val playlist = M3u.parse(Fixtures.text("playlist.m3u").reader())

    @Test fun parsesHeaderAndEntries() {
        assertEquals(listOf("EPG_URL"), playlist.epgUrls)
        assertEquals(7, playlist.entries.size)
        val tf1 = playlist.entries[0]
        assertEquals("FR | TF1 HD", tf1.name)
        assertEquals("TF1.fr", tf1.tvgId)
        assertEquals("http://logos/tf1.png", tf1.logo)
        assertEquals("FR | GÉNÉRALISTES", tf1.group)
        assertEquals(null, playlist.entries[2].tvgId)
    }

    @Test fun classifiesLiveMoviesAndEpisodes() {
        assertEquals(
            listOf(M3u.Kind.LIVE, M3u.Kind.LIVE, M3u.Kind.LIVE, M3u.Kind.MOVIE, M3u.Kind.EPISODE, M3u.Kind.EPISODE, M3u.Kind.EPISODE),
            playlist.entries.map(M3u::classify),
        )
    }

    @Test fun parsesEpisodeNamesAndYears() {
        assertEquals(M3u.EpisodeName("The Office", 1, 2), M3u.episodeName("The Office S01 E02"))
        assertEquals(M3u.EpisodeName("Lupin", 3, 10), M3u.episodeName("Lupin - S03E10"))
        assertEquals("Dune" to 2021, M3u.titleAndYear("Dune (2021)"))
        assertEquals("Ronin" to null, M3u.titleAndYear("Ronin"))
        assertEquals("Films action", M3uConnector.cleanGroup("FR | FILMS ACTION"))
    }
}
