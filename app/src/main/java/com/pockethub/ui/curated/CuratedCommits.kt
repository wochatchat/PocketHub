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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.repo.CommitsViewModel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated commits tab (redesign v2).
 *
 * Ink & Stone: ruled notebook list — mono sha gutter, hairline separators,
 * white plates only for the message block.
 * Jewel Serif Night: jewel-tinted tiles with a corner blob per row.
 */
@Composable
fun CuratedCommitsTab(
    look: StyleLook,
    owner: String,
    repo: String,
    refreshTick: Int = 0,
    ref: String? = null,
    onNavigateToUser: (String) -> Unit = {},
    onCommitClick: (String) -> Unit = {},
    vm: CommitsViewModel = hiltViewModel(),
) {
    val commits by vm.commits.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val listState = rememberRestorableListState(contentReady = commits.isNotEmpty())

    LaunchedEffect(owner, repo, ref) { vm.loadCommits(owner, repo, ref) }
    LaunchedEffect(refreshTick) { if (refreshTick > 0 && owner.isNotBlank()) vm.refresh(owner, repo, ref) }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && !isLoading) vm.loadMore(owner, repo)
    }

    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }

    when {
        isLoading && commits.isEmpty() -> CuratedCommitsSkeleton(look)

        error != null && commits.isEmpty() -> CuratedListMessage(
            look = look,
            text = error ?: "",
            actionLabel = androidx.compose.ui.res.stringResource(R.string.action_retry),
            onAction = { vm.refresh(owner, repo) },
        )

        commits.isEmpty() -> CuratedListMessage(
            look = look,
            text = androidx.compose.ui.res.stringResource(R.string.commit_no_more),
            icon = Icons.Outlined.ListAlt,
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
            verticalArrangement = Arrangement.spacedBy(if (jewel) 10.dp else 0.dp),
        ) {
            items(commits, key = { it.sha }) { commit ->
                if (jewel) {
                    JewelCommitTile(
                        look = look,
                        commit = commit,
                        dateFmt = dateFmt,
                        onNavigateToUser = onNavigateToUser,
                        onClick = { onCommitClick(commit.sha) },
                    )
                } else {
                    InkCommitRow(
                        look = look,
                        commit = commit,
                        dateFmt = dateFmt,
                        onNavigateToUser = onNavigateToUser,
                        onClick = { onCommitClick(commit.sha) },
                    )
                }
            }
            if (isLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            Modifier.size(22.dp),
                            strokeWidth = 1.5.dp,
                            color = if (jewel) pal.accent else pal.ink,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CuratedCommitsSkeleton(look: StyleLook) {
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val pal = look.palette
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = look.metrics.margin, vertical = look.metrics.sectionGap),
        verticalArrangement = Arrangement.spacedBy(if (jewel) 10.dp else 12.dp),
    ) {
        repeat(7) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(if (jewel) 78.dp else 64.dp)
                    .clip(RoundedCornerShape(if (jewel) look.shape.tile else 12.dp))
                    .background(if (jewel) pal.plate else pal.plate),
            )
        }
    }
}

@Composable
private fun InkCommitRow(
    look: StyleLook,
    commit: GitHubApi.Commit,
    dateFmt: DateFormat,
    onNavigateToUser: (String) -> Unit,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val authorLogin = commit.author?.login?.takeIf { it.isNotBlank() }
    val firstLine = (commit.commit?.message ?: "").substringBefore("\n")

    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
            // mono sha gutter
            MonoLabel(commit.sha.take(7), pal.accent, size = 10)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    firstLine,
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        color = pal.ink,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val avatarUrl = commit.author?.avatarUrl
                    if (avatarUrl != null) {
                        PhAsyncImage(
                            model = avatarUrl,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    MonoLabel(
                        authorLogin ?: commit.commit?.author?.name ?: "",
                        pal.secondary,
                        size = 10,
                    )
                    commit.commit?.author?.date?.let { dateStr ->
                        Spacer(Modifier.width(8.dp))
                        MonoLabel(dateFmt.format(parseIsoDate(dateStr)), pal.tertiary, size = 10)
                    }
                }
            }
        }
        Hairline(Modifier.fillMaxWidth(), pal.rule)
    }
}

@Composable
private fun JewelCommitTile(
    look: StyleLook,
    commit: GitHubApi.Commit,
    dateFmt: DateFormat,
    onNavigateToUser: (String) -> Unit,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = true
    val authorLogin = commit.author?.login?.takeIf { it.isNotBlank() }
    val firstLine = (commit.commit?.message ?: "").substringBefore("\n")
    val hue = pal.jewelAt(commit.sha.hashCode())
    val shape = RoundedCornerShape(look.shape.tile)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(hue.copy(alpha = 0.22f))
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                firstLine,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = pal.ink,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoLabel(commit.sha.take(7), hue, size = 10)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(3.dp).clip(CircleShape).background(pal.tertiary))
                Spacer(Modifier.width(8.dp))
                MonoLabel(authorLogin ?: commit.commit?.author?.name ?: "", pal.secondary, size = 10)
                commit.commit?.author?.date?.let { dateStr ->
                    Spacer(Modifier.width(8.dp))
                    MonoLabel(dateFmt.format(parseIsoDate(dateStr)), pal.tertiary, size = 10)
                }
            }
        }
        if (look.blobs.isNotEmpty()) {
            CornerBlob(
                style = look.blobAt((commit.sha.hashCode() and 0x7fffffff)),
                size = 16.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp),
            )
        }
    }
}

/** Curated empty / error plate shared by repo-tab renderers. */
@Composable
internal fun CuratedListMessage(
    look: StyleLook,
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        Modifier.fillMaxSize().padding(horizontal = look.metrics.margin),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                .background(pal.plate)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = pal.tertiary, modifier = Modifier.size(30.dp))
            }
            Text(
                text,
                style = TextStyle(
                    fontFamily = LexendFamily,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = pal.secondary,
                ),
            )
            if (actionLabel != null && onAction != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(look.shape.pill))
                        .background(pal.inverted)
                        .clickable { onAction() }
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Text(
                        actionLabel,
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = pal.onInverted,
                        ),
                    )
                }
            }
        }
    }
}

private fun parseIsoDate(iso: String): Date {
    return runCatching {
        Date.from(java.time.OffsetDateTime.parse(iso.trim().replace(" ", "T")).toInstant())
    }.getOrDefault(Date())
}
