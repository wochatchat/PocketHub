package com.pockethub.ui.curated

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.markdown.LinkKind
import com.pockethub.ui.markdown.MarkdownText
import com.pockethub.ui.repo.formatDate
import com.pockethub.ui.repo.humanReadableSize
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt

/**
 * Curated releases tab (redesign v2).
 *
 * Ink & Stone: white plate per release with a mono tag chip and hairline
 * asset rows. Jewel Serif Night: jewel-tinted tile with a serif tag headline.
 */
@Composable
fun CuratedReleasesTab(
    look: StyleLook,
    releases: List<GitHubApi.Release>,
    repoContext: String,
    defaultBranch: String? = null,
    canDelete: Boolean = false,
    isDeletingRelease: Boolean = false,
    isLoading: Boolean = false,
    onLinkClick: (String, LinkKind) -> Unit,
    onNavigateToUser: (String) -> Unit = {},
    onDownloadAsset: (GitHubApi.Release.ReleaseAsset) -> Unit = {},
    onDeleteRelease: (Long) -> Unit = {},
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val listState = rememberRestorableListState(contentReady = releases.isNotEmpty())
    // Held here rather than inside the lazy item lambda: per-row remember is
    // dropped when the row scrolls out of composition, closing the confirm
    // dialog underneath the user mid-tap.
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }

    when {
        isLoading && releases.isEmpty() -> CuratedReleasesSkeleton(look)

        releases.isEmpty() -> CuratedListMessage(
            look = look,
            text = stringResource(R.string.no_releases_yet),
            icon = Icons.Outlined.Campaign,
        )

        else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = look.metrics.margin,
                end = look.metrics.margin,
                top = look.metrics.sectionGap,
                bottom = look.metrics.bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (jewel) 12.dp else 0.dp),
        ) {
            items(releases, key = { it.id }) { release ->
                ReleaseCard(
                    look = look,
                    jewel = jewel,
                    release = release,
                    repoContext = repoContext,
                    defaultBranch = defaultBranch,
                    canDelete = canDelete,
                    isDeletingRelease = isDeletingRelease,
                    onLinkClick = onLinkClick,
                    onNavigateToUser = onNavigateToUser,
                    onDownloadAsset = onDownloadAsset,
                    onAskDelete = { pendingDeleteId = release.id },
                )
                if (pendingDeleteId == release.id) {
                    AlertDialog(
                        onDismissRequest = { if (!isDeletingRelease) pendingDeleteId = null },
                        title = { Text(stringResource(R.string.delete_release_title)) },
                        text = {
                            Text(
                                stringResource(R.string.delete_release_warning, release.tagName),
                                color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    pendingDeleteId = null
                                    onDeleteRelease(release.id)
                                },
                                enabled = !isDeletingRelease,
                            ) { Text(stringResource(R.string.delete_release_confirm)) }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = { pendingDeleteId = null },
                                enabled = !isDeletingRelease,
                            ) { Text(stringResource(R.string.action_cancel)) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CuratedReleasesSkeleton(look: StyleLook) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = look.metrics.margin, vertical = look.metrics.sectionGap),
        verticalArrangement = Arrangement.spacedBy(if (jewel) 12.dp else 14.dp),
    ) {
        repeat(3) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (jewel) 150.dp else 120.dp)
                    .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                    .background(pal.plate),
            )
        }
    }
}

@Composable
private fun ReleaseCard(
    look: StyleLook,
    jewel: Boolean,
    release: GitHubApi.Release,
    repoContext: String,
    defaultBranch: String?,
    canDelete: Boolean,
    isDeletingRelease: Boolean,
    onLinkClick: (String, LinkKind) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onDownloadAsset: (GitHubApi.Release.ReleaseAsset) -> Unit,
    onAskDelete: () -> Unit,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    val hue = if (jewel) pal.jewelAt(release.id.hashCode()) else pal.well

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (jewel) hue.copy(alpha = 0.22f) else pal.plate)
            .then(if (jewel) Modifier else Modifier.border(1.dp, pal.rule, shape))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(look.shape.pill))
                    .background(if (jewel) pal.inverted else pal.well)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    release.tagName,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        color = if (jewel) pal.onInverted else pal.ink,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (release.prerelease) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(look.shape.pill))
                        .background(if (jewel) Color.Transparent else pal.well)
                        .then(if (jewel) Modifier.border(1.dp, pal.accent, RoundedCornerShape(look.shape.pill)) else Modifier)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        stringResource(R.string.pre_release),
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.5.sp,
                            color = if (jewel) pal.accent else pal.secondary,
                        ),
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (canDelete) {
                Box(
                    Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !isDeletingRelease) { onAskDelete() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.delete_release),
                        modifier = Modifier.size(17.dp),
                        tint = pal.tertiary,
                    )
                }
            }
        }

        release.name?.takeIf { it != release.tagName && it.isNotBlank() }?.let { name ->
            Text(
                name,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = pal.ink,
                ),
            )
        }

        val metaParts = buildList {
            release.publishedAt?.let { add(stringResource(R.string.released_at, formatDate(it))) }
            release.author?.login?.let { add(stringResource(R.string.by_author, it)) }
        }
        if (metaParts.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                release.author?.avatarUrl?.let { url ->
                    PhAsyncImage(
                        model = url,
                        contentDescription = null,
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .clickable { onNavigateToUser(release.author?.login.orEmpty()) },
                    )
                    Spacer(Modifier.width(6.dp))
                }
                MonoLabel(metaParts.joinToString(" · "), pal.secondary, size = 11)
            }
        }

        val displayBody = release.body
            ?.replace(Regex("<!--pockethub-changelog[\\s\\S]*?-->"), "")
            ?.trim()
            .orEmpty()
        if (displayBody.isNotEmpty()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (jewel) Color.Black.copy(alpha = 0.18f) else pal.well)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                MarkdownText(
                    markdown = displayBody.take(2000),
                    modifier = Modifier.fillMaxWidth(),
                    repoContext = repoContext,
                    defaultBranch = defaultBranch,
                    onLinkClick = onLinkClick,
                )
            }
        }

        if (release.assets.isNotEmpty()) {
            if (jewel) Hairline(Modifier.fillMaxWidth(), pal.rule.copy(alpha = 0.35f))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                release.assets.forEach { asset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(look.shape.pill))
                            .clickable { onDownloadAsset(asset) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (jewel) pal.accent else pal.ink,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            asset.name,
                            style = TextStyle(
                                fontFamily = LexendFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.5.sp,
                                color = pal.ink,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        MonoLabel(
                            "${humanReadableSize(asset.size)} · ${asset.downloadCount}",
                            pal.tertiary,
                            size = 10,
                        )
                    }
                }
            }
        }
    }
}
