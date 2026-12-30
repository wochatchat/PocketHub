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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.pockethub.data.local.DownloadEntity
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.offline.OfflineReposViewModel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.util.humanBytes
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated offline repositories list.
 *
 * Ink & Stone: notebook masthead + white plates with a rank numeral.
 * Jewel Serif Night: serif headline ("Offline *repositories*"), jewel-coloured
 * tiles with a corner blob. The ViewModel and [DownloadEntity] rows are the
 * legacy ones; only the chrome and row vocabulary are new.
 */
@Composable
fun CuratedOfflineReposScreen(
    look: StyleLook,
    vm: OfflineReposViewModel,
    onOpenRepo: (url: String, fileName: String) -> Unit,
    onBack: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val repos by vm.repos.collectAsStateWithLifecycle()
    val view = LocalView.current

    Column(
        Modifier
            .fillMaxSize()
            .background(pal.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // ── Masthead ──────────────────────────────────────────────────────────
        Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).padding(top = 10.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CuratedOfflineCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack) { Haptics.tick(view); onBack() }
                Spacer(Modifier.width(10.dp))
                if (jewel) {
                    Eyebrow("pockethub · offline", pal.tertiary)
                } else {
                    Eyebrow("pockethub · notebook", pal.secondary)
                }
                Spacer(Modifier.weight(1f))
                if (repos.isNotEmpty()) {
                    MonoLabel(curatedCount(repos.size.toLong()), pal.secondary, size = 11)
                }
            }
            Spacer(Modifier.height(12.dp))
            if (jewel) {
                JewelHeadline(
                    lead = stringResource(R.string.curated_offline_lead),
                    payload = stringResource(R.string.curated_offline_payload),
                    payloadColor = pal.accent,
                    color = pal.ink,
                    size = 30,
                    maxLines = 2,
                )
            } else {
                InkDisplay(stringResource(R.string.offline_repos), pal.ink, size = 32, maxLines = 2)
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.width(48.dp).height(3.dp)
                        .background(pal.accent, RoundedCornerShape(2.dp)),
                )
            }
        }

        if (repos.isEmpty()) {
            CuratedOfflineEmpty(look)
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = 8.dp, bottom = 24.dp),
            ) {
                repos.forEachIndexed { index, entity ->
                    CuratedOfflineRow(
                        look = look,
                        entity = entity,
                        index = index,
                        onClick = { Haptics.tick(view); onOpenRepo(entity.url, entity.fileName) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CuratedOfflineCircleButton(look: StyleLook, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .background(if (jewel) Color.Transparent else pal.well, CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = stringResource(R.string.action_back), tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedOfflineRow(
    look: StyleLook,
    entity: DownloadEntity,
    index: Int,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.tile)
    val meta = buildString {
        if (entity.repoKey.isNotBlank()) append(entity.repoKey)
        if (entity.releaseTag.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(entity.releaseTag)
        }
        if (isNotEmpty()) append(" · ")
        append(humanBytes(entity.sizeBytes))
    }

    val body: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Column(Modifier.weight(1f)) {
            Text(
                text = entity.fileName,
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
            Spacer(Modifier.height(4.dp))
            MonoLabel(meta, pal.secondary, size = 10)
        }
        MonoLabel("›", pal.tertiary, size = 16)
    }

    if (jewel) {
        val hue = pal.jewelAt(index)
        Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(hue.copy(alpha = 0.20f), shape)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonoLabel(
                text = (index + 1).toString().padStart(2, '0'),
                color = pal.tertiary,
                size = 11,
                modifier = Modifier.width(26.dp),
            )
            body()
        }
    }
}

@Composable
private fun CuratedOfflineEmpty(look: StyleLook) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier.size(52.dp).background(if (jewel) pal.plate else pal.well, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.FolderZip, null, tint = pal.secondary, modifier = Modifier.size(22.dp))
        }
        Text(
            text = stringResource(R.string.curated_offline_empty_title),
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                fontSize = 16.sp,
                color = pal.ink,
            ),
        )
        Text(
            text = stringResource(R.string.curated_offline_empty_hint),
            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary),
        )
    }
}
