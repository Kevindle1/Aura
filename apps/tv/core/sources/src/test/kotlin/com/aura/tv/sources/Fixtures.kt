package com.aura.tv.sources

import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import java.time.ZonedDateTime
import java.time.ZoneId

object Fixtures {
    /** 12/12/2026 20:50, Paris. */
    val NOW: Long = ZonedDateTime.of(2026, 12, 12, 20, 50, 0, 0, ZoneId.of("Europe/Paris")).toInstant().toEpochMilli()

    fun text(name: String): String =
        Fixtures::class.java.getResourceAsStream("/fixtures/$name")!!.bufferedReader().readText()

    fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()
    fun status(code: Int) = MockResponse.Builder().code(code).body("").build()

    /** Serveur de test : la route reçoit la requête et renvoie une réponse (404 si null). */
    fun server(route: (RecordedRequest) -> MockResponse?): MockWebServer {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = route(request) ?: status(404)
        }
        server.start()
        return server
    }
}

/** Coffre de test : « chiffrement » réversible qui garantit que rien n'est écrit en clair. */
class TestVault : Vault {
    override fun seal(plain: ByteArray) = plain.map { (it.toInt() xor 0x5A).toByte() }.toByteArray().reversedArray()
    override fun open(sealed: ByteArray) = sealed.reversedArray().map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
}
