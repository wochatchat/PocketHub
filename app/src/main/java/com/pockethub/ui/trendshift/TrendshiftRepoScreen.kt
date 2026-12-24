package com.pockethub.ui.trendshift

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.data.remote.feed.TrendshiftRepoDetail
import com.pockethub.ui.components.ErrorState
import com.pockethub.ui.components.SectionHeader
import com.pockethub.ui.explore.formatCount
import com.pockethub.ui.explore.LangDot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendshiftRepoScreen(
    onBack: () -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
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

            else -> LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                repoPage(detail, onNavigateToRepo)
            }
        }
    }
}

/** Content of the repo page, mirroring trendshift.io's block order. */
private fun androidx.compose.foundation.lazy.LazyListScope.repoPage(
    detail: TrendshiftRepoDetail,
    onNavigateToRepo: (String, String) -> Unit,
) {
    item(key = "header") { RepoHeader(detail) }
    item(key = "stats") { RepoStats(detail) }
    val daily = detail.momentum?.daily_activities.orEmpty()
    if (daily.isNotEmpty()) {
        item(key = "momentum") { MomentumSection(detail, daily) }
    }
    val placements = detail.momentum?.trendshift_placements.orEmpty()
    if (placements.isNotEmpty()) {
        item(key = "placements") { PlacementSection(placements) }
    }
    val gh = detail.github_trending_history.orEmpty()
    if (placements.isEmpty() && gh.isNotEmpty()) {
        item(key = "gh") { GhTrendingSection(gh) }
    }
    val badges = detail.achievements?.trendshift_badges.orEmpty()
    if (badges.isNotEmpty()) {
        item(key = "achievements") { AchievementsSection(badges) }
    }
    val mentions = detail.social_mentions?.data.orEmpty()
    if (mentions.isNotEmpty()) { item(key = "mentions") { MentionsSection(mentions) }
    }
    item(key = "also") { AlsoLikeSection(detail.also_like, onNavigateToRepo) }
}
