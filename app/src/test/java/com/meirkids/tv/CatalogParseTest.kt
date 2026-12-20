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

    @Test fun bundledCatalogHasHolidaysAndAllResolve() {
        val d = bundled()
        Catalog.replace(d)
        assertEquals(8, d.holidays.size)
        assertTrue(d.extraEpisodes.size >= 20)
        for (h in d.holidays) {
            assertTrue("holiday ${h.slug} has poster", h.poster.startsWith("https://"))
            assertTrue("holiday ${h.slug} has episodes", h.episodeIds.size >= 15)
            val resolved = d.holidayEpisodes(h)
            assertEquals("all episode IDs resolve for ${h.slug}", h.episodeIds.size, resolved.size)
        }
        val extra = d.extraEpisodes.first()
        assertNull("standalone extra has no next episode", Catalog.next(extra))
        assertTrue("standalone extra has thumb", extra.thumb.startsWith("https://"))
    }

    @Test fun parsesHolidaysAndExtrasBackwardCompatible() {
        val tsv = "T\t10\n" +
            "S\t1\ta\tאסי\thttps://x/p.png\t1\t\t100\n" +
            "N\t1\n" +
            "E\t5\t1\tפרק ראשון\t100\n" +
            "X\t99\tפיוט מיוחד\thttps://x/piyut.jpg\t420\n" +
            "H\tNewYear\tראש השנה\thttps://x/ny.jpg\t5,99\n"
        val d = tsv.reader().buffered().use { Catalog.parse(it) }
        assertEquals(1, d.series.size)
        assertEquals(1, d.extraEpisodes.size)
        assertEquals(1, d.holidays.size)
        val ny = d.byHoliday["NewYear"]!!
        assertEquals("ראש השנה", ny.title)
        val eps = d.holidayEpisodes(ny)
        assertEquals(listOf(5L, 99L), eps.map { it.idx })
        assertEquals("https://x/piyut.jpg", d.byIdx[99L]!!.thumb)
        assertEquals(420L, d.byIdx[99L]!!.views)
        assertEquals("חגים", d.byIdx[99L]!!.badge)
        // Old format without X/H still parses cleanly
        val old = "T\t10\nS\t1\ta\tA\thttps://x\t1\t\nN\t1\nE\t5\t1\tx\n".reader().buffered().use { Catalog.parse(it) }
        assertTrue(old.holidays.isEmpty())
        assertTrue(old.extraEpisodes.isEmpty())
    }

    @Test fun searchFindsSeriesEpisodesAndHolidayExtras() {
        val d = bundled()
        val rSeries = CatalogSearch.search(d, "אסי טוביה")
        assertTrue(rSeries.series.any { it.title == "אסי טוביה וחברים" })
        val rDash = CatalogSearch.search(d, "חנוכה")
        assertTrue(rDash.episodes.isNotEmpty())
        val rExtra = CatalogSearch.search(d, "אדון הסליחות")
        assertTrue(rExtra.episodes.any { it.title.contains("אדון הסליחות") })
        val rEmpty = CatalogSearch.search(d, "   ")
        assertTrue(rEmpty.series.isEmpty() && rEmpty.episodes.isEmpty())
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
