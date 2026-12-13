package com.aura.tv.sources

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ConnectorsTest {
    private val http = SourceHttp()
    private var server: MockWebServer? = null

    @After fun tearDown() { server?.close() }

    private suspend fun expectError(kind: SourceException.Kind, block: suspend () -> Unit): SourceException {
        try { block() } catch (e: SourceException) { assertEquals(kind, e.kind); return e }
        fail("SourceException $kind attendue"); error("")
    }

    // --- M3U ---------------------------------------------------------------------------------

    @Test fun m3uWithAnnouncedGuide() = runTest {
        val s = Fixtures.server { r ->
            when (r.url.encodedPath) {
                "/list.m3u" -> Fixtures.ok(Fixtures.text("playlist.m3u").replace("EPG_URL", server!!.url("/guide.xml").toString()))
                "/guide.xml" -> Fixtures.ok(Fixtures.text("guide.xml"))
                else -> null
            }
        }.also { server = it }
        val c = M3uConnector(http)
        val connected = c.connect("src1", SourceDraft(SourceType.M3U, "Ma liste", s.url("/list.m3u").toString()), Fixtures.NOW)
        assertEquals("", connected.config.serverUrl) // l'adresse de playlist est un secret
        assertTrue(connected.secrets.playlistUrl.endsWith("/list.m3u"))

        val snap = c.fetch(connected.config, connected.secrets, Fixtures.NOW)
        assertEquals(listOf("FR | TF1 HD", "France 2", "Ma Chaîne Locale"), snap.channels.map { it.name })
        assertEquals(listOf("Dune"), snap.movies.map { it.title })
        assertEquals(2021, snap.movies[0].year)
        assertEquals(listOf("Films sf"), snap.movies[0].genres)
        val office = snap.series.single()
        assertEquals("The Office", office.title)
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1), office.episodes!!.map { it.season to it.number })
        // Guide : TF1 par tvg-id, France 2 par nom (identifiant XMLTV différent).
        assertEquals(2, snap.programs[snap.channels[0].key]?.size)
        assertEquals(listOf("Magazine"), snap.programs[snap.channels[1].key]?.map { it.title })
        assertNull(snap.programs[snap.channels[2].key])
        assertEquals(snap.channels[0].locator, c.streamUrl(connected.config, connected.secrets, snap.channels[0].locator))
    }

    @Test fun m3uErrors() = runTest {
        val s = Fixtures.server { r -> if (r.url.encodedPath == "/empty.m3u") Fixtures.ok("<html>non</html>") else null }.also { server = it }
        val c = M3uConnector(http)
        expectError(SourceException.Kind.INVALID_INPUT) { c.connect("x", SourceDraft(SourceType.M3U, "", "http://a/b.m3u"), 0) }
        expectError(SourceException.Kind.INVALID_INPUT) { c.connect("x", SourceDraft(SourceType.M3U, "Nom", "  "), 0) }
        val bad = c.connect("x", SourceDraft(SourceType.M3U, "Nom", s.url("/empty.m3u").toString()), 0)
        expectError(SourceException.Kind.BAD_FORMAT) { c.fetch(bad.config, bad.secrets, 0) }
        val missing = c.connect("x", SourceDraft(SourceType.M3U, "Nom", s.url("/absent.m3u?password=topsecret").toString()), 0)
        val e = expectError(SourceException.Kind.NOT_FOUND) { c.fetch(missing.config, missing.secrets, 0) }
        assertFalse("le message ne doit pas contenir de secret", e.message!!.contains("topsecret"))
    }

    @Test fun unreachableServerMessageHasNoCredentials() = runTest {
        val c = M3uConnector(http)
        val conn = c.connect("x", SourceDraft(SourceType.M3U, "Nom", "http://127.0.0.1:1/get.php?username=bob&password=topsecret"), 0)
        val e = expectError(SourceException.Kind.UNREACHABLE) { c.fetch(conn.config, conn.secrets, 0) }
        assertFalse(e.message!!.contains("topsecret"))
    }

    // --- Xtream ------------------------------------------------------------------------------

    private fun xtreamServer(auth: String = Fixtures.text("xtream_auth.json")) = Fixtures.server { r ->
        val q = r.url
        when (q.encodedPath) {
            "/player_api.php" -> {
                if (q.queryParameter("username") != "alice" || q.queryParameter("password") != "s3cret") {
                    Fixtures.ok("""{"user_info":{"auth":0}}""")
                } else when (q.queryParameter("action")) {
                    null -> Fixtures.ok(auth)
                    "get_live_categories" -> Fixtures.ok(Fixtures.text("xtream_live_categories.json"))
                    "get_live_streams" -> Fixtures.ok(Fixtures.text("xtream_live_streams.json"))
                    "get_vod_categories" -> Fixtures.ok(Fixtures.text("xtream_vod_categories.json"))
                    "get_vod_streams" -> Fixtures.ok(Fixtures.text("xtream_vod_streams.json"))
                    "get_series_categories" -> Fixtures.ok(Fixtures.text("xtream_series_categories.json"))
                    "get_series" -> Fixtures.ok(Fixtures.text("xtream_series.json"))
                    "get_series_info" -> if (q.queryParameter("series_id") == "900") Fixtures.ok(Fixtures.text("xtream_series_info.json")) else null
                    else -> null
                }
            }
            "/xmltv.php" -> Fixtures.ok(Fixtures.text("guide.xml"))
            else -> null
        }
    }.also { server = it }

    @Test fun xtreamFullCatalog() = runTest {
        val s = xtreamServer()
        val c = XtreamConnector(http)
        // Adresse collée avec player_api.php : on garde la racine.
        val connected = c.connect("x1", SourceDraft(SourceType.XTREAM, "IPTV", s.url("/player_api.php").toString(), "alice", "s3cret"), Fixtures.NOW)
        assertEquals(s.url("/").toString().trimEnd('/'), connected.config.serverUrl)
        assertEquals("alice", connected.config.username)
        assertEquals("s3cret", connected.secrets.password)
        assertFalse(connected.config.toString().contains("s3cret"))

        val snap = c.fetch(connected.config, connected.secrets, Fixtures.NOW)
        assertEquals(listOf("FR | TF1 FHD", "FR | TF1 HD", "beIN SPORTS 1"), snap.channels.map { it.name })
        assertEquals("FR | SPORT", snap.channels[2].group)
        assertEquals(listOf("Heat", "Ronin"), snap.movies.map { it.title })
        assertEquals(listOf(1995, 1998), snap.movies.map { it.year })
        assertEquals(listOf("Action"), snap.movies[0].genres)
        val bdl = snap.series.single()
        assertEquals(listOf("Drame", "Thriller"), bdl.genres)
        assertEquals(2015, bdl.year)
        assertEquals("http://img/bdl_bg.jpg", bdl.backdrop)
        assertNull(bdl.episodes)
        assertEquals(2, snap.programs[snap.channels[0].key]?.size)

        val episodes = c.episodes(connected.config, connected.secrets, bdl)
        assertEquals(listOf(Triple(1, 1, "Épisode pilote"), Triple(1, 2, "Épisode 2"), Triple(2, 1, "Nouvelle mission")),
            episodes.map { Triple(it.season, it.number, it.title) })
        assertEquals(52, episodes[0].durationMinutes)

        val base = connected.config.serverUrl
        assertEquals("$base/live/alice/s3cret/501.ts", c.streamUrl(connected.config, connected.secrets, snap.channels[0].locator))
        assertEquals("$base/movie/alice/s3cret/7001.mkv", c.streamUrl(connected.config, connected.secrets, snap.movies[0].locator))
        assertEquals("$base/series/alice/s3cret/9001.mkv", c.streamUrl(connected.config, connected.secrets, episodes[0].locator))
    }

    @Test fun xtreamCredentialsFromPastedM3uLink() = runTest {
        val s = xtreamServer()
        val c = XtreamConnector(http)
        val url = s.url("/get.php?username=alice&password=s3cret&type=m3u_plus").toString()
        val connected = c.connect("x1", SourceDraft(SourceType.XTREAM, "IPTV", url), 0)
        assertEquals("alice", connected.config.username)
        assertEquals("s3cret", connected.secrets.password)
        assertFalse(connected.config.serverUrl.contains("s3cret"))
    }

    @Test fun xtreamRejectsWrongPasswordAndExpiredAccount() = runTest {
        val s = xtreamServer(auth = """{"user_info":{"auth":1,"status":"Expired"}}""")
        val c = XtreamConnector(http)
        expectError(SourceException.Kind.UNAUTHORIZED) {
            c.connect("x", SourceDraft(SourceType.XTREAM, "IPTV", s.url("/").toString(), "alice", "faux"), 0)
        }
        val e = expectError(SourceException.Kind.UNAUTHORIZED) {
            c.connect("x", SourceDraft(SourceType.XTREAM, "IPTV", s.url("/").toString(), "alice", "s3cret"), 0)
        }
        assertTrue(e.message!!.contains("Expired"))
        expectError(SourceException.Kind.INVALID_INPUT) { c.connect("x", SourceDraft(SourceType.XTREAM, "IPTV", s.url("/").toString(), "", ""), 0) }
    }

    // --- Jellyfin / Emby ---------------------------------------------------------------------

    private fun jellyfinServer(prefix: String = "") = Fixtures.server { r ->
        val full = r.url.encodedPath
        val path = if (full.startsWith("$prefix/")) full.removePrefix(prefix) else "/absent"
        val auth = r.headers["Authorization"] ?: r.headers["X-Emby-Authorization"].orEmpty()
        when {
            path == "/absent" -> null
            path == "/Users/AuthenticateByName" && r.method == "POST" -> {
                val body = r.body?.utf8().orEmpty()
                if (body.contains("\"Pw\":\"s3cret\"") && auth.contains("Client=\"AURA TV\"")) Fixtures.ok(Fixtures.text("jellyfin_auth.json")) else Fixtures.status(401)
            }
            !auth.contains("Token=\"tok-secret-123\"") -> Fixtures.status(401)
            path == "/Users/user-42/Items" -> when (r.url.queryParameter("IncludeItemTypes")) {
                "Movie" -> Fixtures.ok(Fixtures.text("jellyfin_movies.json"))
                "Series" -> Fixtures.ok(Fixtures.text("jellyfin_series.json"))
                else -> null
            }
            path == "/Shows/s1/Episodes" -> Fixtures.ok(Fixtures.text("jellyfin_episodes.json"))
            else -> null
        }
    }.also { server = it }

    @Test fun jellyfinKeepsOnlyTheToken() = runTest {
        val s = jellyfinServer()
        val c = JellyfinConnector(http, SourceType.JELLYFIN)
        val connected = c.connect("j1", SourceDraft(SourceType.JELLYFIN, "Salon", s.url("/web/index.html#!/home").toString(), "alice", "s3cret"), Fixtures.NOW)
        assertEquals("", connected.secrets.password)
        assertEquals("tok-secret-123", connected.secrets.accessToken)
        assertEquals("user-42", connected.config.remoteUserId)
        assertEquals(s.url("/").toString().trimEnd('/'), connected.config.serverUrl)

        val snap = c.fetch(connected.config, connected.secrets, Fixtures.NOW)
        val amelie = snap.movies[0]
        assertEquals("Amélie", amelie.title)
        assertEquals(122, amelie.durationMinutes)
        assertEquals(listOf("Jean-Pierre Jeunet"), amelie.directors)
        assertEquals(listOf("Audrey Tautou"), amelie.cast)
        assertTrue(amelie.poster!!.contains("/Items/m1/Images/Primary?tag=p1"))
        assertTrue(amelie.backdrop!!.contains("/Items/m1/Images/Backdrop/0?tag=b1"))
        assertFalse("pas de jeton dans les URL d'images", amelie.poster!!.contains("tok-secret"))
        assertNull(snap.movies[1].poster)
        assertEquals(listOf("Dix pour cent"), snap.series.map { it.title })

        val episodes = c.episodes(connected.config, connected.secrets, snap.series[0])
        assertEquals(listOf("Nathalie", "Cécile"), episodes.map { it.title })
        assertEquals(52, episodes[1].durationMinutes)

        val url = c.streamUrl(connected.config, connected.secrets, amelie.locator)
        assertEquals(s.url("/Videos/m1/stream?static=true&ApiKey=tok-secret-123").toString(), url)
    }

    @Test fun embyUnderEmbyPrefixAndBadPassword() = runTest {
        val s = jellyfinServer(prefix = "/emby")
        val c = JellyfinConnector(http, SourceType.EMBY)
        expectError(SourceException.Kind.UNAUTHORIZED) {
            c.connect("e1", SourceDraft(SourceType.EMBY, "Emby", s.url("/").toString(), "alice", "faux"), 0)
        }
        val connected = c.connect("e1", SourceDraft(SourceType.EMBY, "Emby", s.url("/").toString(), "alice", "s3cret"), 0)
        assertTrue(connected.config.serverUrl.endsWith("/emby"))
        val snap = c.fetch(connected.config, connected.secrets, 0)
        assertEquals(2, snap.movies.size)
        assertTrue(c.streamUrl(connected.config, connected.secrets, "m1").endsWith("/emby/Videos/m1/stream?static=true&api_key=tok-secret-123"))
    }
}
