package com.pockethub.ui.curated

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.download.openLocalFile
import com.pockethub.data.local.DownloadEntity
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.download.DownloadTab
import com.pockethub.ui.download.DownloadViewModel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.util.humanBytes
import java.io.File
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated downloads screen (redesign v2) — same [DownloadViewModel] and the
 * same active/completed tabs as the legacy screen; only the chrome, the
 * progress well and the file plates are restyled.
 *
 * Ink & Stone: paper canvas, "Downloads" display title + blue underline, a
 * black segmented tab pill and white plates with a mono progress figure.
 * Jewel Serif Night: serif headline, one white capsule tab strip, jewel tiles
 * (hue per row) with a corner blob and a white progress bar.
 */
@Composable
fun CuratedDownloadScreen(
    look: StyleLook,
    initialTab: DownloadTab,
    onBack: () -> Unit,
    vm: DownloadViewModel,
) {
    val pal = look.palette
    val view = LocalView.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val context = LocalContext.current

    var selectedTab by rememberSaveable { mutableIntStateOf(if (initialTab == DownloadTab.DONE) 1 else 0) }
    val active by vm.activeList.collectAsState()
    val done by vm.doneList.collectAsState()

    // Same auto-switch as the legacy screen: jump to Done when the last
    // active download finishes.
    var hadActive by remember { mutableStateOf(active.isNotEmpty()) }
    LaunchedEffect(active.size) {
        if (active.isEmpty() && hadActive) selectedTab = 1
        hadActive = active.isNotEmpty()
    }

    var pendingDelete by remember { mutableStateOf<DownloadEntity?>(null) }
    val folderUri by vm.downloadFolderUri.collectAsState()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            vm.setDownloadFolder(uri.toString())
        }
    }

    val list = if (selectedTab == 0) active else done
    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        LazyColumn(
            state = rememberRestorableListState(contentReady = list.isNotEmpty()),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
        ) {
            item(key = "cd_header") {
                Column(Modifier.statusBarsPadding().padding(horizontal = look.metrics.margin)) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CuratedDlCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) {
                            Haptics.tick(view); onBack()
                        }
                        Spacer(Modifier.weight(1f))
                        CuratedDlCircleButton(
                            look = look,
                            icon = Icons.Outlined.FolderOpen,
                            description = stringResource(R.string.download_folder_change),
                            tint = if (folderUri != null) (if (jewel) pal.jewels[0] else InkBlue) else pal.ink,
                            onClick = { Haptics.tick(view); picker.launch(null) },
                        )
                    }
                    Spacer(Modifier.height(if (jewel) 18.dp else 14.dp))
                    if (jewel) {
                        JewelHeadline(
                            lead = stringResource(R.string.curated_download_lead),
                            payload = stringResource(R.string.download_screen_title),
                            payloadColor = pal.jewels[1],
                            color = pal.ink,
                            size = 30,
                            maxLines = 2,
                        )
                    } else {
                        InkDisplay(stringResource(R.string.download_screen_title), pal.ink, size = 34, maxLines = 1)
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.width(64.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(InkBlue))
                    }
                    Spacer(Modifier.height(6.dp))
                    MonoLabel(
                        text = stringResource(R.string.curated_download_counts, active.size, done.size),
                        color = pal.tertiary,
                        size = 11,
                    )
                    Spacer(Modifier.height(14.dp))
                    CuratedDlTabStrip(look, selectedTab, active.size, done.size, onPick = {
                        Haptics.tick(view); selectedTab = it
                    })
                    Spacer(Modifier.height(12.dp))
                }
            }

            when {
                selectedTab == 0 && active.isEmpty() -> item(key = "cd_empty_active") {
                    CuratedDlEmpty(look, Icons.Outlined.Download, stringResource(R.string.download_empty_active))
                }
                selectedTab == 1 && done.isEmpty() -> item(key = "cd_empty_done") {
                    CuratedDlEmpty(look, Icons.Outlined.TaskAlt, stringResource(R.string.download_empty_done))
                }
                selectedTab == 0 -> itemsIndexed(active, key = { _, e -> "cd_active_${e.url}" }) { idx, entity ->
                    CuratedDlActiveTile(
                        look = look,
                        index = idx,
                        entity = entity,
                        onRetry = { vm.retry(entity.url) },
                        onCancel = { vm.cancel(entity.url) },
                    )
                }
                else -> itemsIndexed(done, key = { _, e -> "cd_done_${e.url}" }) { idx, entity ->
                    CuratedDlDoneTile(
                        look = look,
                        index = idx,
                        entity = entity,
                        onOpen = {
                            val f = File(entity.localPath)
                            if (!f.exists()) vm.removeCompleted(entity.url) else openLocalFile(context, f)
                        },
                        onRemove = { pendingDelete = entity },
                    )
                }
            }
        }
    }

    // Delete confirmation — deleting a finished download removes the file too.
    pendingDelete?.let { target ->
        CuratedSheet(look = look, onDismiss = { pendingDelete = null }) {
            CuratedSheetTitle(look, stringResource(R.string.download_delete_confirm_title))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.download_delete_confirm_message, target.fileName),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_cancel),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { pendingDelete = null },
                )
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_delete),
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        pendingDelete = null
                        vm.removeCompleted(target.url)
                    },
                )
            }
        }
    }
}

// ── Masthead pieces ───────────────────────────────────────────────────────────

@Composable
private fun CuratedDlCircleButton(
    look: StyleLook,
    icon: ImageVector,
    description: String,
    tint: Color = look.palette.ink,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedDlTabStrip(
    look: StyleLook,
    selected: Int,
    activeCount: Int,
    doneCount: Int,
    onPick: (Int) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val stripShape = RoundedCornerShape(look.shape.pill)
    val labels = listOf(
        stringResource(R.string.download_tab_active) to activeCount,
        stringResource(R.string.download_tab_done) to doneCount,
    )
    Row(
        Modifier.fillMaxWidth().background(pal.inverted, stripShape).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { i, (label, count) ->
            val isSel = selected == i
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(look.shape.pill))
                    .background(if (isSel) pal.canvas else Color.Transparent)
                    .clickable { onPick(i) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = if (isSel) pal.ink else pal.onInvertedSecondary,
                    ),
                    maxLines = 1,
                )
                if (count > 0) {
                    Spacer(Modifier.width(6.dp))
                    MonoLabel(count.toString(), if (isSel) (if (jewel) pal.jewels[0] else InkBlue) else pal.onInvertedSecondary, size = 10)
                }
            }
        }
    }
}

@Composable
private fun CuratedDlEmpty(look: StyleLook, icon: ImageVector, message: String) {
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
            Icon(icon, null, tint = pal.secondary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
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

// ── Tiles ─────────────────────────────────────────────────────────────────────

/** Shared tile chrome: Ink white plate, Jewel jewel-tinted tile + corner blob. */
@Composable
private fun CuratedDlTile(
    look: StyleLook,
    index: Int,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.tile)
    if (jewel) {
        val hue = pal.jewelAt(index)
        Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)) {
            Box(
                Modifier.fillMaxWidth()
                    .background(hue.copy(alpha = 0.20f), shape)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
            ) { content() }
            if (look.blobs.isNotEmpty()) {
                CornerBlob(
                    style = look.blobAt(index),
                    size = 18.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 10.dp),
                )
            }
        }
    } else {
        Box(
            Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)
                .background(Color.White, shape)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) { content() }
    }
}

@Composable
private fun CuratedDlActiveTile(
    look: StyleLook,
    index: Int,
    entity: DownloadEntity,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val failed = entity.status == "FAILED"
    val pct = entity.progressPct.coerceIn(0, 100)
    CuratedDlTile(look, index, onClick = null) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape)
                        .background(if (jewel) pal.jewelAt(index) else pal.inverted),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (failed) Icons.Outlined.Refresh else Icons.Outlined.Download,
                        contentDescription = null,
                        tint = if (jewel) Color.Black else Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entity.fileName,
                        style = TextStyle(
                            fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                            fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = pal.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    MonoLabel(
                        text = entity.repoKey + (entity.releaseTag?.let { " · $it" } ?: ""),
                        color = pal.secondary,
                        size = 10,
                        maxLines = 1,
                    )
                }
                if (failed) {
                    CuratedDlIconAction(Icons.Outlined.Refresh, stringResource(R.string.download_action_retry), pal.secondary, onRetry)
                }
                CuratedDlIconAction(Icons.Outlined.Delete, stringResource(R.string.download_action_cancel), pal.secondary, onCancel)
            }
            Spacer(Modifier.height(10.dp))
            if (!failed) {
                val track = if (jewel) Color.White.copy(alpha = 0.16f) else pal.well
                val fill = if (jewel) Color.White else pal.inverted
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(track)) {
                    Box(
                        Modifier.fillMaxWidth((entity.sizeBytes.takeIf { it > 0 }?.let { pct / 100f } ?: 0.08f).coerceIn(0.02f, 1f))
                            .height(4.dp).clip(RoundedCornerShape(2.dp)).background(fill),
                    )
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    MonoLabel("$pct%", pal.ink, size = 11)
                    MonoLabel(
                        "${humanBytes(entity.downloadedBytes)} / ${humanBytes(entity.sizeBytes)}",
                        pal.secondary,
                        size = 10,
                    )
                }
            } else {
                Text(
                    entity.errorMsg.ifBlank { stringResource(R.string.download_failed_generic) },
                    style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, color = Color(0xFFD14343)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CuratedDlDoneTile(
    look: StyleLook,
    index: Int,
    entity: DownloadEntity,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    CuratedDlTile(look, index, onClick = onOpen) {
        Row(Modifier.fillMaxWidth().padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .background(if (jewel) pal.jewelAt(index) else pal.inverted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Outlined.InsertDriveFile,
                    contentDescription = null,
                    tint = if (jewel) Color.Black else Color.White,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    entity.fileName,
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = pal.ink,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                MonoLabel(
                    text = "${entity.repoKey}${if (entity.releaseTag.isNotBlank()) " · ${entity.releaseTag}" else ""} · ${humanBytes(entity.sizeBytes)}",
                    color = pal.secondary,
                    size = 10,
                    maxLines = 1,
                )
            }
            CuratedDlIconAction(Icons.Outlined.Delete, stringResource(R.string.download_action_delete), pal.secondary, onRemove)
        }
    }
}

@Composable
private fun CuratedDlIconAction(icon: ImageVector, description: String, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(17.dp))
    }
}

private val InkBlue = Color(0xFF2563EB)
