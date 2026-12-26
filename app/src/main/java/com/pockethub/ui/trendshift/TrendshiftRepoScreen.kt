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
import androidx.compose.runtime.LaunchedEffect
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
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.ui.components.ErrorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendshiftRepoScreen(
    onBack: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToTrendshiftRepo: (Int) -> Unit,
    vm: TrendshiftRepoViewModel = hiltViewModel(),
) {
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
                // Argument swap on also_like reuse (launchSingleTop) keeps this
                // composable alive; jump back to the top for the new repo.
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                LaunchedEffect(detail.id) { if (!listState.isScrollInProgress) listState.scrollToItem(0) }
                LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState) {
                repoPage(
                    detail = detail,
                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                    onNavigateToRepo = onNavigateToRepo,
                    onOpenAlsoLike = onNavigateToTrendshiftRepo,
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
 */
private fun androidx.compose.foundation.lazy.LazyListScope.repoPage(
    detail: TrendshiftRepoDetail,
    onOpenUrl: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onOpenAlsoLike: (Int) -> Unit,
) {
    item(key = "header") {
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

    val mentions = detail.social_mentions?.data.orEmpty()
    if (mentions.isNotEmpty()) {
        item(key = "mentions") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SectionTitle(stringResource(R.string.ts_mentions_title), stringResource(R.string.ts_mentions_subtitle))
                MentionsSection(mentions, onOpenUrl)
            }
        }
    }

    if (detail.also_like.isNotEmpty()) {
        item(key = "also") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SectionTitle(
                    stringResource(R.string.ts_also_like_title),
                    stringResource(R.string.ts_also_like_subtitle, detail.full_name),
                )
                AlsoLikeSection(detail.also_like, onOpenAlsoLike)
            }
        }
    }
    item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
}
