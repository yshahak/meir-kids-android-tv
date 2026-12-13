package com.meirkids.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CatalogParseTest {
    private fun bundled(): CatalogData {
        val f = listOf("src/main/assets/catalog.tsv", "app/src/main/assets/catalog.tsv").map { File(it) }.first { it.exists() }
        return f.bufferedReader(Charsets.UTF_8).use { Catalog.parse(it) }
    }

    @Test fun bundledCatalogIsValid() {
        val d = bundled()
        assertTrue("series", d.series.size >= 60)
        assertTrue("episodes", d.episodeCount >= 3000)
        assertTrue(d.valid())
        assertEquals("אסי טוביה וחברים", d.series.first().title)
        assertTrue(d.series.all { it.poster.startsWith("https://") && it.seasons.isNotEmpty() })
    }

    @Test fun tagsAndRows() {
        val d = bundled()
        val ktan = d.series.filter { "ktantanim" in it.tags }.map { it.title }
        val parasha = d.series.filter { "parasha" in it.tags }.map { it.title }
        assertTrue(ktan.contains("לילה טוב"))
        assertTrue(parasha.contains("פרשיהו"))
    }

    @Test fun episodesAreSequentialAndNextWorks() {
        val d = bundled()
        Catalog.replace(d)
        for (s in d.series) for (se in s.seasons) assertEquals((1..se.eps.size).toList(), se.eps.map { it.num })
        val first = d.series.first().seasons.first().eps.first()
        assertNotNull(Catalog.next(first))
        assertEquals(first.series.seasons.first().eps[1].idx, Catalog.next(first)!!.idx)
    }

    @Test fun rejectsTinyCatalog() {
        val d = "T\t10\nS\t1\ta\tA\thttps://x\t1\t\nN\t1\nE\t5\t1\tx\n".reader().buffered().use { Catalog.parse(it) }
        assertEquals(1, d.series.size)
        assertTrue(!d.valid())
    }
}
