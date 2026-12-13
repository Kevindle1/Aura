package com.aura.tv.sources

import com.aura.tv.model.ChannelPlan
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

/**
 * Temps de préparation d'un abonnement réel (12 064 chaînes, 106 897 films, 24 420 séries).
 * Lancé seulement avec `-Pbench` : l'interpréteur seul approche un téléviseur juste après installation.
 */
class CatalogBuildBench {
    private val prefixes = listOf("FR | ", "FR - ", "[FR] ", "EN: ", "", "NF| ")
    private val tags = listOf("", " 4K", " [VOSTFR]", " HD", " (MULTI)", " FHD")

    fun snapshot(scale: Int = 1): SourceSnapshot {
        val channels = (1..12_064 / scale).map { i ->
            SChannel("c$i", "${prefixes[i % 6]}Chaîne $i${if (i % 3 == 0) " HD" else ""}", group = "FR | Groupe ${i % 40}", logo = "http://img/l$i.png", locator = "$i")
        }
        val movies = (1..106_897 / scale).map { i ->
            SMovie("m$i", "${prefixes[i % 6]}Film numéro ${i / 2}${tags[i % 6]}", year = 1990 + i % 35, durationMinutes = 100,
                genres = listOf("Drame", "Action"), synopsis = "Résumé $i", cast = listOf("Acteur ${i % 900}", "Actrice ${i % 700}"),
                poster = "http://img/p$i.jpg", addedAtMillis = 1_700_000_000_000L + i, locator = "$i.mkv", group = "VOD | Catégorie ${i % 80}")
        }
        val series = (1..24_420 / scale).map { i ->
            SSeries("s$i", "${prefixes[i % 6]}Série $i", year = 2000 + i % 25, genres = listOf("Drame"), synopsis = "Résumé $i",
                cast = listOf("Acteur ${i % 500}"), poster = "http://img/s$i.jpg", group = "SÉRIES | Cat ${i % 30}")
        }
        return SourceSnapshot("big", 0, channels, movies, series)
    }

    @Test fun parts() {
        assumeTrue(System.getProperty("aura.bench") != null)
        val plan = ChannelPlan.free()
        val titles = (1..10_000).map { "FR | Film numéro $it 4K [VOSTFR]" }
        fun t(name: String, f: (String) -> Any?) { val ms = measureTimeMillis { titles.forEach { f(it) } }; println("BENCH part $name : $ms ms / 10 000") }
        t("mediaId") { CatalogIndex.mediaId("big", "m", it) }
        t("normalize") { CatalogIndex.normalize(it) }
        t("versions") { Versions.split(it) }
        t("plan") { plan.match(it) }
        t("adult") { Parental.isAdultLabel(it) }
        t("cleanGroup") { M3uConnector.cleanGroup(it) }
    }

    @Test fun realSizeBuildTime() {
        assumeTrue(System.getProperty("aura.bench") != null)
        val plan = ChannelPlan.free()
        val snap = snapshot(scale = 10)
        val ms = measureTimeMillis { CatalogIndex.build(listOf(snap), plan) }
        println("BENCH build 1/10 (interpréteur) : $ms ms → abonnement complet ≈ ${ms * 10 / 1000} s")
        assertEquals(true, ms > 0)
    }
}
