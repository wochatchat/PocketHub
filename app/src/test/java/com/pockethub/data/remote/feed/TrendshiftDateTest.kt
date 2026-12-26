package com.pockethub.data.remote.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Date-window helpers behind the daily/weekly/monthly/yearly toolbar stepper. */
class TrendshiftDateTest {

    @Test fun `sanitize keeps only keys that fit the period`() {
        assertEquals("2026-12-24", TrendshiftDates.sanitize(TrendshiftPeriod.DAILY, " 2026-12-24 "))
        assertEquals("", TrendshiftDates.sanitize(TrendshiftPeriod.DAILY, "2026-12"))
        assertEquals("2026-W52", TrendshiftDates.sanitize(TrendshiftPeriod.WEEKLY, "2026-W52"))
        assertEquals("2026-12", TrendshiftDates.sanitize(TrendshiftPeriod.MONTHLY, "2026-12"))
        assertEquals("2026", TrendshiftDates.sanitize(TrendshiftPeriod.YEARLY, "2026"))
        assertEquals("", TrendshiftDates.sanitize(TrendshiftPeriod.YEARLY, "2026-12"))
    }

    @Test fun `isoDay trims timestamp to a date`() {
        assertEquals("2026-12-24", TrendshiftDates.isoDay("2026-12-24T00:00:00Z"))
        assertEquals("", TrendshiftDates.isoDay(null))
        assertEquals("", TrendshiftDates.isoDay("today"))
    }

    @Test fun `shortLabel omits the year inside the current year`() {
        assertEquals("Dec 24", TrendshiftDates.shortLabel("2026-12-24", 2026))
        assertEquals("Dec 24, 2025", TrendshiftDates.shortLabel("2025-12-24", 2026))
    }

    @Test fun `step moves one day back and clamps at today`() {
        assertTrue(TrendshiftDates.step(TrendshiftPeriod.DAILY, "2026-12-30", -1) < "2026-12-30")
        assertEquals(TrendshiftDates.todayKey(), TrendshiftDates.step(TrendshiftPeriod.DAILY, TrendshiftDates.todayKey(), 1))
    }

    @Test fun `step rolls weeks across the year boundary`() {
        assertEquals("2025-W52", TrendshiftDates.step(TrendshiftPeriod.WEEKLY, "2026-W01", -1))
    }

    @Test fun `step rolls months across the year boundary`() {
        assertEquals("2025-12", TrendshiftDates.step(TrendshiftPeriod.MONTHLY, "2026-01", -1))
    }

    @Test fun `weeksOfYear is 52 or 53`() {
        assertTrue(TrendshiftDates.weeksOfYear(2026).size in 52..53)
        assertEquals(53, TrendshiftDates.weeksOfYear(2020).size)
    }

    @Test fun `controlLabel is empty for the current window`() {
        assertEquals("", TrendshiftDates.controlLabel(TrendshiftPeriod.DAILY, ""))
        assertEquals("W51", TrendshiftDates.controlLabel(TrendshiftPeriod.WEEKLY, "2026-W51"))
        assertEquals("Dec 2026", TrendshiftDates.controlLabel(TrendshiftPeriod.MONTHLY, "2026-12"))
        assertEquals("2025", TrendshiftDates.controlLabel(TrendshiftPeriod.YEARLY, "2025"))
    }

    @Test fun `isAtOrAfterNow is true for the current window only`() {
        assertTrue(TrendshiftDates.isAtOrAfterNow(TrendshiftPeriod.DAILY, ""))
        assertTrue(TrendshiftDates.isAtOrAfterNow(TrendshiftPeriod.DAILY, TrendshiftDates.todayKey()))
        assertFalse(TrendshiftDates.isAtOrAfterNow(TrendshiftPeriod.DAILY, "2020-01-01"))
    }

    @Test fun `date params map per period`() {
        val daily = mutableListOf<String>()
        appendTrendshiftDateParams(TrendshiftPeriod.DAILY, "2026-12-23", daily)
        assertEquals(listOf("date=2026-12-23"), daily)

        val weekly = mutableListOf<String>()
        appendTrendshiftDateParams(TrendshiftPeriod.WEEKLY, "2026-W52", weekly)
        assertEquals(listOf("year=2026", "week=52"), weekly)

        val monthly = mutableListOf<String>()
        appendTrendshiftDateParams(TrendshiftPeriod.MONTHLY, "2026-11", monthly)
        assertEquals(listOf("year=2026", "month=11"), monthly)

        val yearly = mutableListOf<String>()
        appendTrendshiftDateParams(TrendshiftPeriod.YEARLY, "2025", yearly)
        assertEquals(listOf("year=2025"), yearly)

        val blank = mutableListOf<String>()
        appendTrendshiftDateParams(TrendshiftPeriod.DAILY, "", blank)
        assertTrue(blank.isEmpty())
    }
}
