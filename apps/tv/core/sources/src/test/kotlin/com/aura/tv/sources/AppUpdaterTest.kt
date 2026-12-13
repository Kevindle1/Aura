package com.aura.tv.sources

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest

class AppUpdaterTest {
    @get:Rule val tmp = TemporaryFolder()

    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }

    private fun manifest(code: Int, hash: String = sha, apkUrl: String) =
        """{"versionCode":$code,"versionName":"0.$code.0","apkUrl":"$apkUrl","sha256":"$hash","size":${apk.size},"notes":"Nouveautés"}"""

    private fun ok(bytes: ByteArray) = MockResponse.Builder().code(200).body(Buffer().write(bytes)).build()

    @Test fun detectsNewerVersionDownloadsAndVerifies() = runTest {
        lateinit var json: String
        val server = Fixtures.server { r ->
            when (r.url.encodedPath) {
                "/update.json" -> ok(json.toByteArray())
                "/aura.apk" -> ok(apk)
                else -> null
            }
        }
        json = manifest(3, apkUrl = server.url("/aura.apk").toString())
        val updater = AppUpdater(requireHttps = false)
        assertNull("déjà à jour", updater.check(server.url("/update.json").toString(), currentVersionCode = 3))
        val m = updater.check(server.url("/update.json").toString(), currentVersionCode = 2)!!
        assertEquals("0.3.0", m.versionName)

        var last = 0f
        val file = updater.download(m, tmp.root.resolve("u/aura.apk")) { last = it }
        assertArrayEquals(apk, file.readBytes())
        assertEquals(1f, last)
        server.close()
    }

    @Test fun refusesTamperedApkAndPlainHttp() = runTest {
        val server = Fixtures.server { r -> if (r.url.encodedPath == "/aura.apk") ok(apk) else null }
        val bad = UpdateManifest(3, "0.3.0", server.url("/aura.apk").toString(), "0".repeat(64))
        try {
            AppUpdater(requireHttps = false).download(bad, tmp.root.resolve("aura.apk"))
            fail("APK modifié accepté")
        } catch (e: UpdateException) {
            assertTrue(e.message!!.contains("empreinte"))
        }
        assertFalse("rien d'installable ne reste", tmp.root.resolve("aura.apk").exists() || tmp.root.resolve("aura.apk.part").exists())

        try {
            AppUpdater().check(server.url("/update.json").toString(), 1) // http:// refusé en production
            fail("HTTP accepté")
        } catch (e: UpdateException) {
            assertTrue(e.message!!.contains("HTTPS"))
        }
        server.close()
    }

    @Test fun missingReleaseGivesClearMessage() = runTest {
        val server = Fixtures.server { null }
        try {
            AppUpdater(requireHttps = false).check(server.url("/update.json").toString(), 1)
            fail()
        } catch (e: UpdateException) {
            assertEquals("Aucune version publiée pour l'instant.", e.message)
        }
        server.close()
    }
}
