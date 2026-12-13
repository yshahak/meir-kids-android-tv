package com.meirkids.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test fun bundledCatalogHasViews() {
        val d = bundled()
        assertTrue(d.series.all { it.views > 0 })
        assertTrue(d.byIdx.values.count { it.views > 0 } > 3000)
        for (s in d.series) assertEquals(s.views, s.seasons.sumOf { se -> se.eps.sumOf { it.views } })
    }

    @Test fun parsesViewsWhenPresent() {
        val tsv = "T\t10\nS\t1\ta\tA\thttps://x\t2\tpopular,action\t1500\nN\t1\nE\t5\t1\tx\t1000\nE\t6\t2\ty\t500\n"
        val d = tsv.reader().buffered().use { Catalog.parse(it) }
        assertEquals(1500L, d.series[0].views)
        assertEquals(setOf("popular", "action"), d.series[0].tags)
        assertEquals(listOf(1000L, 500L), d.series[0].seasons[0].eps.map { it.views })
    }

    @Test fun parsesOldAndPartialTsvWithoutViews() {
        val old = "T\t10\nS\t1\ta\tA\thttps://x\t2\t\nN\t0\nE\t5\t1\tx\nE\t6\t2\ty\n"
        val d = old.reader().buffered().use { Catalog.parse(it) }
        assertEquals(0L, d.series[0].views)
        assertEquals(listOf(0L, 0L), d.series[0].seasons[0].eps.map { it.views })
        val bad = "T\t10\nS\t1\ta\tA\thttps://x\t1\ttag\tabc\nN\t0\nE\t5\t1\tx\t\n"
        val d2 = bad.reader().buffered().use { Catalog.parse(it) }
        assertEquals(0L, d2.series[0].views); assertEquals(0L, d2.series[0].seasons[0].eps[0].views)
    }

    @Test fun formatViewsIsShortAndHebrew() {
        assertNull(formatViews(0)); assertNull(formatViews(-5))
        assertEquals("1 צפיות", formatViews(1))
        assertEquals("840 צפיות", formatViews(840))
        assertEquals("999 צפיות", formatViews(999))
        assertEquals("1K צפיות", formatViews(1000))
        assertEquals("1.2K צפיות", formatViews(1234))
        assertEquals("4.2K צפיות", formatViews(4299))
        assertEquals("12K צפיות", formatViews(12_345))
        assertEquals("999K צפיות", formatViews(999_999))
        assertEquals("1M צפיות", formatViews(1_000_000))
        assertEquals("1.4M צפיות", formatViews(1_450_000))
        assertEquals("14M צפיות", formatViews(14_107_604))
    }
}
