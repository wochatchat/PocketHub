package com.pockethub.ui.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pockethub.R
import com.pockethub.data.remote.feed.TrendshiftDates
import com.pockethub.data.remote.feed.TrendshiftPeriod
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex

/**
 * Toolbar above the Trendshift list. Same capsule FilterChip row as the other
 * Explore sources (Komi platform/category chips), carrying the site's three
 * filters: period, date window and language.
 *
 *   [ Daily ] [ Weekly ] [ Monthly ] [ Yearly ]
 *   [ ‹ Today (UTC) › ] [ All languages ▾ ]
 */
@Composable
internal fun TrendshiftToolbar(
    period: TrendshiftPeriod,
    dateKey: String,
    language: String,
    onPickPeriod: (TrendshiftPeriod) -> Unit,
    onPickDate: (String) -> Unit,
    onOpenLanguages: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(TrendshiftPeriod.entries.toList(), key = { it.id }) { p ->
                FilterChip(
                    selected = p == period,
                    onClick = { onPickPeriod(p) },
                    label = {
                        Text(trendshiftPeriodText(p), style = MaterialTheme.typography.labelMedium)
                    },
                    colors = trendshiftChipColors(),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TrendshiftDateStepper(period, dateKey, onPickDate)
            TrendshiftLanguageButton(language, onOpenLanguages)
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** The app's capsule filter chip colours, as used by the other Explore sources. */
@Composable
internal fun trendshiftChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
internal fun trendshiftPeriodText(period: TrendshiftPeriod): String = when (period) {
    TrendshiftPeriod.DAILY -> stringResource(R.string.ts_period_daily)
    TrendshiftPeriod.WEEKLY -> stringResource(R.string.ts_period_weekly)
    TrendshiftPeriod.MONTHLY -> stringResource(R.string.ts_period_monthly)
    TrendshiftPeriod.YEARLY -> stringResource(R.string.ts_period_yearly)
}

/**
 * ‹ label › stepper, matching the site's "Previous / Next week" arrows. On the
 * daily tier the label opens a calendar; on the other tiers it opens a small
 * year/month/week picker. The › arrow is disabled at the current window.
 */
@Composable
private fun TrendshiftDateStepper(
    period: TrendshiftPeriod,
    dateKey: String,
    onPick: (String) -> Unit,
) {
    var pickerOpen by remember { mutableStateOf(false) }
    val canForward = !TrendshiftDates.isAtOrAfterNow(period, dateKey)
    val label = dateControlText(period, dateKey)
    val shape = RoundedCornerShape(999.dp)

    Row(
        modifier = Modifier
            .height(32.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.ts_date_previous),
            modifier = Modifier.size(32.dp).clickable {
                onPick(TrendshiftDates.step(period, dateKey, -1))
            }.padding(4.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clickable { pickerOpen = true }.padding(horizontal = 4.dp),
        )
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = stringResource(R.string.ts_date_next),
            modifier = Modifier.size(32.dp).clickable(enabled = canForward) {
                if (canForward) onPick(TrendshiftDates.step(period, dateKey, 1))
            }.padding(4.dp),
            tint = if (canForward) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.outlineVariant,
        )
    }

    if (pickerOpen) {
        TrendshiftDatePickerSheet(
            period = period,
            current = dateKey,
            onPick = { pickerOpen = false; onPick(it) },
            onDismiss = { pickerOpen = false },
        )
    }
}

/** "Today (UTC)" for the current window, otherwise the short window label. */
@Composable
private fun dateControlText(period: TrendshiftPeriod, dateKey: String): String {
    if (dateKey.isBlank()) {
        return when (period) {
            TrendshiftPeriod.DAILY -> stringResource(R.string.ts_date_today_utc)
            TrendshiftPeriod.WEEKLY -> stringResource(R.string.ts_date_this_week)
            TrendshiftPeriod.MONTHLY -> stringResource(R.string.ts_date_this_month)
            TrendshiftPeriod.YEARLY -> stringResource(R.string.ts_date_this_year)
        }
    }
    return TrendshiftDates.controlLabel(period, dateKey).ifBlank {
        stringResource(R.string.ts_date_today)
    }
}

/**
 * Window picker. Daily shows a month calendar (future days disabled), weekly
 * lists the weeks of the chosen year, monthly the twelve months, yearly the
 * years back to 2015.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrendshiftDatePickerSheet(
    period: TrendshiftPeriod,
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text(
                text = stringResource(R.string.ts_date_pick_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Spacer(Modifier.height(12.dp))
            when (period) {
                TrendshiftPeriod.DAILY -> TrendshiftCalendar(current, onPick)
                TrendshiftPeriod.WEEKLY -> TrendshiftWeekPicker(current, onPick)
                TrendshiftPeriod.MONTHLY -> TrendshiftMonthPicker(current, onPick)
                TrendshiftPeriod.YEARLY -> TrendshiftYearPicker(current, onPick)
            }
        }
    }
}

/** Month grid for the daily tier; dates after today (UTC) are not selectable. */
@Composable
private fun TrendshiftCalendar(current: String, onPick: (String) -> Unit) {
    val today = remember { TrendshiftDates.todayKey() }
    var year by remember { mutableStateOf(today.substring(0, 4).toInt()) }
    var month by remember { mutableStateOf(today.substring(5, 7).toInt()) }
    val selected = if (current.isBlank()) today else current
    val nowY = today.substring(0, 4).toInt()
    val nowM = today.substring(5, 7).toInt()

    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.ts_date_previous),
            modifier = Modifier.size(32.dp).clickable {
                if (month == 1) { month = 12; year -= 1 } else month -= 1
            }.padding(4.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "${TrendshiftDates.monthName(month)} $year",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val atNow = year == nowY && month == nowM
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = stringResource(R.string.ts_date_next),
            modifier = Modifier.size(32.dp).clickable(enabled = !atNow) {
                if (!atNow) { if (month == 12) { month = 1; year += 1 } else month += 1 }
            }.padding(4.dp),
            tint = if (atNow) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    val days = remember(year, month) { daysInMonth(year, month) }
    val firstDow = remember(year, month) { firstWeekday(year, month) } // 0 = Monday
    val cells: List<String?> = List(firstDow) { null } + (1..days).map { d ->
        "%04d-%02d-%02d".format(year, month, d)
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                Text(
                    d,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(36.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.width(36.dp).height(32.dp))
                    } else {
                        val disabled = day > today
                        val isSel = day == selected
                        Box(
                            Modifier.size(36.dp, 32.dp).background(
                                if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(6.dp),
                            ).clickable(enabled = !disabled) { onPick(day) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                day.substring(8).toInt().toString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = when {
                                    isSel -> MaterialTheme.colorScheme.onPrimary
                                    disabled -> MaterialTheme.colorScheme.outlineVariant
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                            )
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.width(36.dp)) }
            }
        }
    }
}

private fun daysInMonth(year: Int, month: Int): Int = java.util.Calendar.getInstance(
    java.util.TimeZone.getTimeZone("UTC"),
).let { c ->
    c.clear(); c.set(year, month - 1, 1)
    c.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
}

/** 0 = Monday … 6 = Sunday for the first of [year]/[month]. */
private fun firstWeekday(year: Int, month: Int): Int {
    val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
    c.clear(); c.set(year, month - 1, 1)
    return (c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
}

/** ISO weeks for the weekly tier; the current week comes first and is labelled. */
@Composable
private fun TrendshiftWeekPicker(current: String, onPick: (String) -> Unit) {
    val nowWeek = remember { TrendshiftDates.currentWeekKey() }
    var year by remember { mutableStateOf((current.ifBlank { nowWeek }).substring(0, 4).toInt()) }
    val nowYear = nowWeek.substring(0, 4).toInt()
    YearStepper(year, nowYear, onYear = { year = it })
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TrendshiftDates.weeksOfYear(year).reversed().chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { wk ->
                    val key = "%04d-W%02d".format(year, wk)
                    val disabled = key > nowWeek
                    val sel = key == (current.ifBlank { nowWeek })
                    Pill(
                        text = "W$wk",
                        selected = sel,
                        enabled = !disabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(key) },
                    )
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Small selectable pill used inside the picker sheets. */
@Composable
private fun Pill(
    text: String,
    selected: Boolean,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .height(36.dp)
            .background(
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape,
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape,
            )
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = when {
                selected -> MaterialTheme.colorScheme.onPrimary
                !enabled -> MaterialTheme.colorScheme.outlineVariant
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/** ‹ 2026 › year header shared by the week/month/year pickers. */
@Composable
private fun YearStepper(year: Int, maxYear: Int, onYear: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
            contentDescription = stringResource(R.string.ts_date_previous),
            modifier = Modifier.size(32.dp).clickable(enabled = year > 2015) {
                if (year > 2015) onYear(year - 1)
            }.padding(4.dp),
            tint = if (year > 2015) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.outlineVariant,
        )
        Text(
            year.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = stringResource(R.string.ts_date_next),
            modifier = Modifier.size(32.dp).clickable(enabled = year < maxYear) {
                if (year < maxYear) onYear(year + 1)
            }.padding(4.dp),
            tint = if (year < maxYear) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

/** Twelve month pills for the monthly tier. */
@Composable
private fun TrendshiftMonthPicker(current: String, onPick: (String) -> Unit) {
    val nowKey = remember { TrendshiftDates.currentMonthKey() }
    val sel = current.ifBlank { nowKey }
    var year by remember { mutableStateOf(sel.substring(0, 4).toInt()) }
    YearStepper(year, nowKey.substring(0, 4).toInt()) { year = it }
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (1..12).toList().chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { mo ->
                    val key = "%04d-%02d".format(year, mo)
                    Pill(
                        text = TrendshiftDates.monthName(mo),
                        selected = key == sel,
                        enabled = key <= nowKey,
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(key) },
                    )
                }
            }
        }
    }
}

/** Year pills for the yearly tier. */
@Composable
private fun TrendshiftYearPicker(current: String, onPick: (String) -> Unit) {
    val nowYear = remember { TrendshiftDates.currentYearKey().toInt() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ((nowYear - 10)..nowYear).toList().reversed().chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { y ->
                    val key = y.toString()
                    Pill(
                        text = key,
                        selected = key == (current.ifBlank { nowYear.toString() }),
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(key) },
                    )
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** "All languages ▾" / "Dart ▾" — opens the language sheet. */
@Composable
private fun TrendshiftLanguageButton(language: String, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .height(32.dp)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(onClick = onOpen)
            .padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = language.ifBlank { stringResource(R.string.ts_language_all) },
            style = MaterialTheme.typography.labelMedium,
            color = if (language.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(2.dp))
        Icon(
            Icons.Outlined.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

object TrendshiftToolbarDefaults {
    /** The language dropdown order on the site — most common first. */
    val COMMON_LANGUAGES = listOf(
        "JavaScript", "TypeScript", "Go", "PHP", "Java", "C#", "Python", "Ruby",
        "Rust", "C++", "Dart", "Swift", "Kotlin", "Zig",
    )
}

/**
 * Language dropdown. The site lists 16 common languages; ours also searches
 * the full `/languages` list (a few hundred) once the user types.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrendshiftLanguageSheet(
    current: String,
    languages: List<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val common = TrendshiftToolbarDefaults.COMMON_LANGUAGES
    val full = remember(languages) { languages.ifEmpty { common } }
    val shown = remember(query, full) {
        if (query.isBlank()) common.filter { it in full } + full.filterNot { it in common }.take(20)
        else full.filter { it.contains(query, ignoreCase = true) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp)) {
            Text(stringResource(R.string.ts_language_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text(stringResource(R.string.ts_language_search_hint)) },
            )
            Spacer(Modifier.height(8.dp))
            LanguageRow(
                label = stringResource(R.string.ts_language_all),
                selected = current.isBlank(),
                swatch = null,
                onClick = { onPick("") },
            )
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(shown, key = { it }) { lang ->
                    LanguageRow(
                        label = lang,
                        selected = current == lang,
                        swatch = parseColorHex(languageColorHex(lang)),
                        onClick = { onPick(lang) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageRow(label: String, selected: Boolean, swatch: Color?, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (swatch != null) {
            Box(Modifier.size(10.dp).background(swatch, RoundedCornerShape(50)))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                Icons.Outlined.Check,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
