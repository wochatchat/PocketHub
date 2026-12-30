package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.HistoryEntry
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.languageColorHex
import com.pockethub.ui.components.parseColorHex
import com.pockethub.ui.history.HistoryViewModel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated browse-history screen (redesign v2) — same [HistoryViewModel] and
 * the same "clear all" semantics; restyled chrome and rows.
 *
 * Ink & Stone: black "History" display + slate underline, rows are white
 * plates with a leading rank numeral; a tail row clears the whole list.
 * Jewel Serif Night: serif headline ("Repos you've *visited*"), jewel tiles
 * whose hue rotates per row, a corner blob per tile; clearing goes through a
 * confirm sheet since it cannot be undone.
 */
@Composable
fun CuratedHistoryScreen(
    look: StyleLook,
    vm: HistoryViewModel,
    onNavigateToRepo: (String, String) -> Unit,
    onBack: () -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val history by vm.history.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(pal.canvas).navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().padding(horizontal = look.metrics.margin)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CuratedHistoryCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) {
                        Haptics.tick(view); onBack()
                    }
                    Spacer(Modifier.weight(1f))
                    Eyebrow(if (jewel) "showroom · history" else "field notes · history", pal.secondary)
                    if (history.isNotEmpty()) {
                        Spacer(Modifier.width(10.dp))
                        CuratedHistoryCircleButton(look, Icons.Outlined.Delete, stringResource(R.string.action_clear)) {
                            Haptics.tick(view); confirmClear = true
                        }
                    }
                }
                Spacer(Modifier.height(if (jewel) 16.dp else 12.dp))
                if (jewel) {
                    JewelHeadline(
                        lead = stringResource(R.string.curated_history_lead),
                        payload = stringResource(R.string.curated_history_payload),
                        payloadColor = pal.jewels[1],
                        color = pal.ink,
                        size = 28,
                        maxLines = 2,
                    )
                } else {
                    InkDisplay(
                        text = stringResource(R.string.browse_history),
                        color = pal.ink,
                        size = 32,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(64.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(InkBlue))
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonoLabel(
                        text = history.size.toString().padStart(2, '0'),
                        color = if (jewel) pal.jewels[0] else pal.ink,
                        size = 11,
                    )
                    Spacer(Modifier.width(6.dp))
                    Eyebrow(stringResource(R.string.curated_history_count), pal.tertiary)
                }
                Spacer(Modifier.height(10.dp))
            }

            if (history.isEmpty()) {
                CuratedHistoryEmpty(look)
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(history, key = { _, e -> "${e.owner}/${e.repo}@${e.visitedAt}" }) { idx, entry ->
                        CuratedHistoryRow(
                            look = look,
                            entry = entry,
                            index = idx,
                            onClick = { onNavigateToRepo(entry.owner, entry.repo) },
                            onRemove = { vm.remove(entry.owner, entry.repo) },
                        )
                    }
                    item(key = "ch_footer_gap") { Spacer(Modifier.height(28.dp)) }
                }
            }
        }
    }

    if (confirmClear) {
        CuratedSheet(look = look, onDismiss = { confirmClear = false }) {
            CuratedSheetTitle(look, stringResource(R.string.curated_history_clear_title))
            Text(
                text = stringResource(R.string.curated_history_clear_message),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_cancel),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { confirmClear = false },
                )
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_clear),
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        confirmClear = false
                        vm.clear()
                    },
                )
            }
        }
    }
}

private val InkBlue = Color(0xFF2563EB)

@Composable
private fun CuratedHistoryCircleButton(
    look: StyleLook,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedHistoryRow(
    look: StyleLook,
    entry: HistoryEntry,
    index: Int,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.tile)
    val stars = entry.stars ?: 0

    val body: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Column(Modifier.weight(1f)) {
            Text(
                text = "${entry.owner}/${entry.repo}",
                style = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                    fontWeight = if (jewel) FontWeight.Medium else FontWeight.SemiBold,
                    fontSize = if (jewel) 17.sp else 15.sp,
                    color = pal.ink,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            entry.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Spacer(Modifier.height(3.dp))
                Text(
                    text = desc,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 17.sp, color = pal.secondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                entry.language?.let { lang ->
                    val dot = parseColorHex(languageColorHex(lang)) ?: pal.tertiary
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
                    Spacer(Modifier.width(5.dp))
                    MonoLabel(lang, pal.secondary, size = 10)
                    Spacer(Modifier.width(12.dp))
                }
                MonoLabel("★ ${curatedCount(stars.toLong())}", pal.secondary, size = 10)
                Spacer(Modifier.width(10.dp))
                MonoLabel("⑂ ${curatedCount((entry.forks ?: 0).toLong())}", pal.secondary, size = 10)
                Spacer(Modifier.width(12.dp))
                MonoLabel(curatedAgoEpoch(entry.visitedAt), pal.tertiary, size = 10)
            }
        }
    }

    if (jewel) {
        val hue = pal.jewelAt(index)
        Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(hue.copy(alpha = 0.20f), shape)
                    .clip(shape)
                    .clickable { Haptics.tick(view); onClick() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PhAsyncImage(
                    model = entry.avatarUrl ?: "https://github.com/${entry.owner}.png?size=80",
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(12.dp))
                body()
            }
            if (look.blobs.isNotEmpty()) {
                CornerBlob(
                    style = look.blobAt(index),
                    size = 16.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 10.dp),
                )
            }
        }
    } else {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = look.metrics.margin, vertical = 4.dp)
                .background(Color.White, shape)
                .clip(shape)
                .clickable { Haptics.tick(view); onClick() }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonoLabel(
                text = (index + 1).toString().padStart(2, '0'),
                color = pal.tertiary,
                size = 11,
                modifier = Modifier.width(26.dp),
            )
            PhAsyncImage(
                model = entry.avatarUrl ?: "https://github.com/${entry.owner}.png?size=80",
                contentDescription = null,
                modifier = Modifier.size(32.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(12.dp))
            body()
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .clickable { Haptics.tick(view); onRemove() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Delete, stringResource(R.string.action_delete), tint = pal.tertiary, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Hairline(Modifier.padding(horizontal = look.metrics.margin).fillMaxWidth(), pal.rule)
    }
}

@Composable
private fun CuratedHistoryEmpty(look: StyleLook) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(if (jewel) pal.plate else pal.well),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.History, null, tint = pal.secondary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.history_empty),
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = pal.secondary,
            ),
        )
    }
}
