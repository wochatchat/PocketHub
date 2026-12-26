package com.pockethub.data.remote.feed

import java.util.Calendar
import java.util.TimeZone


/**
 * Date window of a Trendshift recommendations request, mirroring the site's
 * per-period controls: calendar for daily, week picker for weekly, month for
 * monthly, year for yearly.
 *
 * [key] is what gets persisted in FeedSourceConfig.trendshiftDate:
 *   DAILY   "2026-12-24"  (blank = today, UTC)
 *   WEEKLY  "2026-W52"    (blank = current week)
 *   MONTHLY "2026-12"     (blank = current month)
 *   YEARLY  "2026"        (blank = current year)
 */
data class TrendshiftDateKey(val period: TrendshiftPeriod, val key: String) {
    val isCurrent: Boolean get() = key.isBlank()

    /**
     * The date the API should be queried with. Empty means "let the server
     * pick the current window".
     */
    fun apiDate(): String = key
}

/**
 * Append the API query params that select a [dateKey] window: daily takes
 * `date`, weekly `year`+`week`, monthly `year`+`month`, yearly `year`.
 * Shared by the detail-free feed loader and the API client.
 */
fun appendTrendshiftDateParams(period: TrendshiftPeriod, dateKey: String, out: MutableList<String>) {
    val k = TrendshiftDates.sanitize(period, dateKey)
    if (k.isBlank()) return
    when (period) {
        TrendshiftPeriod.DAILY -> out.add("date=" + k)
        TrendshiftPeriod.WEEKLY -> {
            val parts = k.split("-W")
            out.add("year=" + parts[0])
            out.add("week=" + (parts.getOrNull(1) ?: "").toIntOrNull())
        }
        TrendshiftPeriod.MONTHLY -> {
            val parts = k.split("-")
            out.add("year=" + parts[0])
            out.add("month=" + (parts.getOrNull(1) ?: "").toIntOrNull())
        }
        TrendshiftPeriod.YEARLY -> out.add("year=" + k)
    }
}

/** Parsers / formatters for [TrendshiftDateKey.key], all in UTC like the site. */
object TrendshiftDates {
    private val DAY_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val MONTH_RE = Regex("^\\d{4}-\\d{2}$")
    private val WEEK_RE = Regex("^\\d{4}-W\\d{2}$")
    private val YEAR_RE = Regex("^\\d{4}$")
    private val ISO_DAY = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")

    /** Drop a persisted key that does not fit [period] (e.g. after switching period). */
    fun sanitize(period: TrendshiftPeriod, raw: String?): String {
        val k = raw?.trim().orEmpty()
        if (k.isEmpty()) return ""
        val ok = when (period) {
            TrendshiftPeriod.DAILY -> DAY_RE.matches(k)
            TrendshiftPeriod.WEEKLY -> WEEK_RE.matches(k)
            TrendshiftPeriod.MONTHLY -> MONTH_RE.matches(k)
            TrendshiftPeriod.YEARLY -> YEAR_RE.matches(k)
        }
        return if (ok) k else ""
    }

    /** "2026-12-24T00:00:00Z" -> "2026-12-24" (or "" when unparsable). */
    fun isoDay(raw: String?): String {
        val m = ISO_DAY.find(raw.orEmpty()) ?: return ""
        return "${m.groupValues[1]}-${m.groupValues[2]}-${m.groupValues[3]}"
    }

    /** "2026-12-24" -> "Dec 24" / "Dec 24, 2025" when the year differs. */
    fun shortLabel(day: String, nowYear: Int): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(day) ?: return day
        val y = m.groupValues[1].toIntOrNull() ?: return day
        val mo = m.groupValues[2].toIntOrNull() ?: return day
        val d = m.groupValues[3].toIntOrNull() ?: return day
        val mon = MONTHS.getOrNull(mo - 1) ?: return day
        return if (y == nowYear) "$mon $d" else "$mon $d, $y"
    }

    private val MONTHS = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )

    fun monthName(month: Int): String = MONTHS.getOrNull(month - 1) ?: ""

    private fun utcNow(): Calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))

    /** Today in UTC as "YYYY-MM-DD". */
    fun todayKey(): String = dayKey(utcNow())

    private fun dayKey(c: Calendar): String = "%04d-%02d-%02d".format(
        c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
    )

    /** Current ISO week as "YYYY-Www". */
    fun currentWeekKey(): String {
        val c = utcNow()
        c.firstDayOfWeek = Calendar.MONDAY
        c.minimalDaysInFirstWeek = 4
        // The ISO week-year can differ from the calendar year around New
        // Year, so take the year that owns this week (its Thursday).
        val mon = c.clone() as Calendar
        mon.add(Calendar.DAY_OF_MONTH, 4 - isoDow(c))
        return "%04d-W%02d".format(mon.get(Calendar.YEAR), c.get(Calendar.WEEK_OF_YEAR))
    }

    /** ISO day-of-week: Monday 1 … Sunday 7 (Calendar's is Sun 1 … Sat 7). */
    private fun isoDow(c: Calendar): Int {
        val d = c.get(Calendar.DAY_OF_WEEK)
        return if (d == Calendar.SUNDAY) 7 else d - 1
    }

    /** Current UTC month as "YYYY-MM". */
    fun currentMonthKey(): String {
        val c = utcNow()
        return "%04d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
    }

    fun currentYearKey(): String = utcNow().get(Calendar.YEAR).toString()

    /** The key that means "now" for a period — used by the "Today" chip. */
    fun nowKey(period: TrendshiftPeriod): String = when (period) {
        TrendshiftPeriod.DAILY -> todayKey()
        TrendshiftPeriod.WEEKLY -> currentWeekKey()
        TrendshiftPeriod.MONTHLY -> currentMonthKey()
        TrendshiftPeriod.YEARLY -> currentYearKey()
    }

    /** One step back (-1) / forward (+1) in the period's own unit. */
    fun step(period: TrendshiftPeriod, key: String, delta: Int): String {
        val base = key.ifBlank { nowKey(period) }
        return when (period) {
            TrendshiftPeriod.DAILY -> stepDay(base, delta)
            TrendshiftPeriod.WEEKLY -> stepWeek(base, delta)
            TrendshiftPeriod.MONTHLY -> stepMonth(base, delta)
            TrendshiftPeriod.YEARLY -> stepYear(base, delta)
        }
    }

    /** True when [key] is at or beyond the current window (the › arrow is disabled). */
    fun isAtOrAfterNow(period: TrendshiftPeriod, key: String): Boolean {
        val k = key.ifBlank { return true }
        return k >= nowKey(period)
    }

    private fun stepDay(key: String, delta: Int): String {
        val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").find(key) ?: return todayKey()
        val c = utcNow()
        c.clear()
        c.set(
            m.groupValues[1].toInt(), m.groupValues[2].toInt() - 1, m.groupValues[3].toInt(),
        )
        c.add(Calendar.DAY_OF_MONTH, delta)
        val out = dayKey(c)
        return if (out > todayKey()) todayKey() else out
    }

    private fun stepWeek(key: String, delta: Int): String {
        val m = Regex("^(\\d{4})-W(\\d{2})$").find(key) ?: return currentWeekKey()
        val y = m.groupValues[1].toInt()
        val w = m.groupValues[2].toInt()
        val n = weekCount(y)
        var ny = y
        var nw = w + delta
        if (nw < 1) { ny -= 1; nw = weekCount(ny) }
        if (nw > n) { ny += 1; nw = 1 }
        val out = "%04d-W%02d".format(ny, nw)
        return if (out > currentWeekKey()) currentWeekKey() else out
    }

    /** ISO weeks in [year] — 53 in long years. */
    private fun weekCount(year: Int): Int {
        // Dec 28 is always in the year's last ISO week, so its week number
        // is the year's week count (52 in short years, 53 in long ones).
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        c.firstDayOfWeek = Calendar.MONDAY
        c.minimalDaysInFirstWeek = 4
        c.clear()
        c.set(year, Calendar.DECEMBER, 28)
        return c.get(Calendar.WEEK_OF_YEAR)
    }

    private fun stepMonth(key: String, delta: Int): String {
        val m = Regex("^(\\d{4})-(\\d{2})$").find(key) ?: return currentMonthKey()
        var y = m.groupValues[1].toInt()
        var mo = m.groupValues[2].toInt() + delta
        if (mo < 1) { y -= 1; mo = 12 }
        if (mo > 12) { y += 1; mo = 1 }
        val out = "%04d-%02d".format(y, mo)
        return if (out > currentMonthKey()) currentMonthKey() else out
    }

    private fun stepYear(key: String, delta: Int): String {
        val y = (key.toIntOrNull() ?: return currentYearKey()) + delta
        val out = y.toString()
        return if (out > currentYearKey()) currentYearKey() else out
    }

    /** Short label shown on the date control, e.g. "Today (UTC)" / "W52" / "Dec 2026" / "2026". */
    fun controlLabel(period: TrendshiftPeriod, key: String): String {
        val cur = key.isBlank() || key == nowKey(period)
        return when (period) {
            TrendshiftPeriod.DAILY -> if (cur) "" else key
            TrendshiftPeriod.WEEKLY -> {
                val w = key.substringAfter("-W", "").trimStart('0')
                if (w.isEmpty()) "" else "W$w"
            }
            TrendshiftPeriod.MONTHLY -> {
                val m = Regex("^(\\d{4})-(\\d{2})$").find(key) ?: return ""
                "${monthName(m.groupValues[2].toInt())} ${m.groupValues[1]}"
            }
            TrendshiftPeriod.YEARLY -> key
        }
    }

    /** ISO week numbers present in [year] — 52, or 53 in long years. */
    fun weeksOfYear(year: Int): List<Int> = (1..weekCount(year)).toList()
}
