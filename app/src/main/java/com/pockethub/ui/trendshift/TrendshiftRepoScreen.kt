package com.pockethub.ui.trendshift

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.feed.TrendshiftDates
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.ui.components.ErrorState
import com.pockethub.ui.curated.CuratedTrendshiftScreen
import com.pockethub.ui.theme.currentStyleLook

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendshiftRepoScreen(
    onBack: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    vm: TrendshiftRepoViewModel = hiltViewModel(),
) {
    val curatedLook = currentStyleLook()
    if (curatedLook != null) {
        CuratedTrendshiftScreen(
            look = curatedLook,
            onBack = onBack,
            onNavigateToRepo = onNavigateToRepo,
            vm = vm,
        )
        return
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val detail = state.detail

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        detail?.full_name ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                    }
                },
                actions = {
                    detail?.github_url?.takeIf { it.isNotBlank() }?.let { url ->
                        IconButton(onClick = { uriHandler.openUri(url) }) {
                            Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null)
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            state.loading -> Box(
                Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            detail == null -> Box(Modifier.fillMaxSize().padding(padding)) {
                ErrorState(message = state.error ?: "", onRetry = { vm.load() })
            }

            else -> {
                LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                repoPage(
                    detail = detail,
                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                    onNavigateToRepo = onNavigateToRepo,
                    onOpenAlsoLike = onNavigateToRepo,
                )
                }
            }
        }
    }
}

/**
 * Content of the repo page in the site's block order:
 * header → momentum ("Activity and trending") → achievements → social
 * mentions → you might also like.
 *
 * Sections are emitted as separate lazy items rather than one block per
 * section: a Trendshift payload can carry 10 long mentions and 9 related
 * repos, and laying that whole subtree out inside a single item crashed
 * intermittently on some devices.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.repoPage(    detail: TrendshiftRepoDetail,
    onOpenUrl: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onOpenAlsoLike: (String, String) -> Unit,
) {
    item(key = "header", contentType = "header") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            RepoHeader(
                detail = detail,
                onOpenUrl = onOpenUrl,
                onOpenRepo = {
                    detail.full_name.split("/").takeIf { it.size == 2 }?.let { (o, r) ->
                        onNavigateToRepo(o, r)
                    }
                },
            )
        }
    }

    val momentum = detail.momentum
    if (momentum != null && (momentum.daily_activities.isNotEmpty() || momentum.monthly_activities.isNotEmpty())) {
        item(key = "momentum") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SectionTitle(stringResource(R.string.ts_momentum_title), stringResource(R.string.ts_momentum_subtitle))
                MomentumCard(momentum, detail.language)
            }
        }
    }

    detail.achievements?.let { a ->
        if (a.trendshift_badges.isNotEmpty() || a.github_trending_first != null) {
            item(key = "achievements") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    AchievementsCard(a)
                }
            }
        }
    }

    // Each mention group and each "also like" row is its own lazy item: the
    // site's payload can carry 10 long posts plus 9 related repos, and
    // stuffing all of that into one item makes the list measure and lay out a
    // very deep subtree in a single frame — which crashed intermittently on
    // lower-end devices. Splitting keeps every item small.
    val mentions = detail.social_mentions?.data.orEmpty()
    if (mentions.isNotEmpty()) {
        item(key = "mentions_title") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SectionTitle(stringResource(R.string.ts_mentions_title), stringResource(R.string.ts_mentions_subtitle))
            }
        }
        val groups = mentions
            .sortedByDescending { it.posted_at.orEmpty() }
            .groupBy { TrendshiftDates.isoDay(it.posted_at) }
        groups.forEach { (day, list) ->
            item(key = "mention_$day", contentType = "mention") {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    MentionGroup(day, list, onOpenUrl)
                }
            }
        }
    }

    if (detail.also_like.isNotEmpty()) {
        item(key = "also_title") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SectionTitle(
                    stringResource(R.string.ts_also_like_title),
                    stringResource(R.string.ts_also_like_subtitle, detail.full_name),
                )
            }
        }
        AlsoLikeSection(detail.also_like, onOpenAlsoLike)
    }
    item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
}
