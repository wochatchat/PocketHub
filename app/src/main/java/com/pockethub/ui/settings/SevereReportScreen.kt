package com.pockethub.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.reporting.IssueEvent
import com.pockethub.data.reporting.IssueGroup
import com.pockethub.data.reporting.IssueKind
import com.pockethub.data.reporting.IssueReportAggregator
import com.pockethub.data.reporting.IssueReportFormat
import com.pockethub.ui.curated.CuratedSheet
import com.pockethub.ui.curated.CuratedSheetButton
import com.pockethub.ui.curated.Eyebrow
import com.pockethub.ui.curated.InkDisplay
import com.pockethub.ui.curated.JewelHeadline
import com.pockethub.ui.curated.MonoLabel
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec

/**
 * Severe-issue report screen: groups raw events by fingerprint and shows
 * "what broke, how often, on which build" instead of dumping the ring buffer.
 *
 * Rendered in both curated skins; legacy (no curated style) falls back to the
 * plain Material list.
 */
@Composable
fun SevereReportScreen(
    look: StyleLook?,
    events: List<IssueEvent>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    val groups = remember(events) { IssueReportAggregator.group(events) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmSend by remember { mutableStateOf(false) }

    if (look == null) {
        SevereReportLegacy(events, groups, onBack, onRefresh, onClear)
        return
    }
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight

    Column(Modifier.fillMaxSize().background(pal.canvas).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(if (jewel) pal.well else pal.plate)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), tint = pal.ink, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Eyebrow(stringResource(R.string.section_severe_issues), pal.tertiary)
                if (jewel) {
                    JewelHeadline("", stringResource(R.string.severe_report_title), pal.accent, pal.ink, size = 24, maxLines = 1)
                } else {
                    InkDisplay(stringResource(R.string.severe_report_title), pal.ink, size = 22, maxLines = 1)
                }
            }
        }

        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.severe_issues_none_local),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, color = pal.secondary),
                )
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "summary") {
                    SevereSummary(look, groups)
                }
                items(groups, key = { it.fingerprint }) { g ->
                    SevereGroupCard(
                        look = look,
                        group = g,
                        expanded = g.fingerprint in expanded,
                        onToggle = {
                            expanded = if (g.fingerprint in expanded) expanded - g.fingerprint else expanded + g.fingerprint
                        },
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CuratedSheetButton(look, stringResource(R.string.action_delete), primary = false) { confirmClear = true }
                Spacer(Modifier.weight(1f))
                CuratedSheetButton(look, stringResource(R.string.severe_issues_send_now), primary = true, enabled = events.isNotEmpty()) {
                    confirmSend = true
                }
            }
        }
    }

    if (confirmClear) {
        CuratedSheet(look, { confirmClear = false }) {
            CuratedSheetTitleLook(look, stringResource(R.string.severe_clear_confirm_title))
            Text(
                stringResource(R.string.severe_clear_confirm_body, events.size),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(look, stringResource(R.string.action_cancel), primary = false) { confirmClear = false }
                CuratedSheetButton(look, stringResource(R.string.action_delete), primary = true) {
                    confirmClear = false
                    onClear()
                }
            }
        }
    }
    if (confirmSend) {
        CuratedSheet(look, { confirmSend = false }) {
            CuratedSheetTitleLook(look, stringResource(R.string.severe_send_confirm_title))
            Text(
                stringResource(R.string.severe_send_confirm_body, groups.size, events.size),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(look, stringResource(R.string.action_cancel), primary = false) { confirmSend = false }
                CuratedSheetButton(look, stringResource(R.string.severe_issues_send_now), primary = true) {
                    confirmSend = false
                    sendIssueReportByEmail(context, events)
                }
            }
        }
    }
}

@Composable
private fun CuratedSheetTitleLook(look: StyleLook, title: String) {
    val pal = look.palette
    Column(Modifier.padding(top = 4.dp, bottom = 10.dp)) {
        if (look.spec == StyleSpec.JewelSerifNight) {
            JewelHeadline("", title, pal.accent, pal.ink, size = 22, maxLines = 2)
        } else {
            InkDisplay(title, pal.ink, size = 22, maxLines = 2)
        }
    }
}

@Composable
private fun SevereSummary(look: StyleLook, groups: List<IssueGroup>) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val total = groups.sumOf { it.count }
    val crashes = groups.filter { it.kind == IssueKind.CRASH }.sumOf { it.count }
    val anrs = groups.filter { it.kind == IssueKind.ANR }.sumOf { it.count }
    val other = total - crashes - anrs
    val shape = RoundedCornerShape(if (jewel) 26.dp else 16.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(pal.plate).padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            SummaryMetric(look, total.toString(), stringResource(R.string.severe_metric_total))
            SummaryMetric(look, crashes.toString(), stringResource(R.string.severe_metric_crash))
            SummaryMetric(look, anrs.toString(), stringResource(R.string.severe_metric_anr))
            if (other > 0) SummaryMetric(look, other.toString(), stringResource(R.string.severe_metric_error))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.severe_grouped_hint, groups.size, total),
            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 17.sp, color = pal.secondary),
        )
    }
}

@Composable
private fun SummaryMetric(look: StyleLook, value: String, label: String) {
    val pal = look.palette
    Column {
        Text(
            value,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = pal.ink),
        )
        Text(
            label,
            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary),
        )
    }
}

@Composable
private fun SevereGroupCard(
    look: StyleLook,
    group: IssueGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) 26.dp else 16.dp)
    val accent = when (group.kind) {
        IssueKind.CRASH -> Color(0xFFD64545)
        IssueKind.ANR -> Color(0xFFD69A2D)
        IssueKind.ERROR -> pal.secondary
    }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(pal.plate).clickable(onClick = onToggle).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(8.dp))
            MonoLabel(group.kindLabel(), accent)
            Spacer(Modifier.weight(1f))
            Text(
                "×${group.count}",
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = pal.ink),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = pal.tertiary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            group.title,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp, color = pal.ink),
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.severe_group_meta, group.versions.joinToString(", "), group.firstIso, group.lastIso),
            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, lineHeight = 15.sp, color = pal.secondary),
        )
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(pal.rule))
            Spacer(Modifier.height(10.dp))
            Text(
                group.sample.stackTrace,
                style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, lineHeight = 15.sp, color = pal.secondary),
            )
            if (group.sample.extra.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                group.sample.extra.forEach { (k, v) ->
                    Text(
                        "$k: $v",
                        style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, lineHeight = 15.sp, color = pal.tertiary),
                    )
                }
            }
        }
    }
}

@Composable
private fun IssueGroup.kindLabel(): String = when (kind) {
    IssueKind.CRASH -> stringResource(R.string.severe_metric_crash)
    IssueKind.ANR -> stringResource(R.string.severe_metric_anr)
    IssueKind.ERROR -> stringResource(R.string.severe_metric_error)
}

@Composable
private fun SevereReportLegacy(
    events: List<IssueEvent>,
    groups: List<IssueGroup>,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("←", Modifier.clickable(onClick = onBack).padding(8.dp))
                Text(stringResource(R.string.severe_report_title))
                Spacer(Modifier.weight(1f))
            }
        }
        if (groups.isEmpty()) {
            item { Text(stringResource(R.string.severe_issues_none_local)) }
        }
        items(groups, key = { it.fingerprint }) { g ->
            Text(g.title + "  ×" + g.count)
            Text(g.sample.stackTrace.take(600))
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.action_delete), Modifier.clickable(onClick = onClear))
                Text(stringResource(R.string.severe_issues_send_now), Modifier.clickable { sendIssueReportByEmail(context, events) })
            }
        }
    }
}
