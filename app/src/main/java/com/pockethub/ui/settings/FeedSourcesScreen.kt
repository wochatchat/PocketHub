package com.pockethub.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.R
import com.pockethub.data.remote.feed.FeedSourceConfig
import com.pockethub.data.remote.feed.FeedSourceOption
import com.pockethub.data.remote.feed.FeedTab
import com.pockethub.ui.components.SectionHeader

/**
 * Picks the data source backing each Explore tab and (when supported) the
 * custom base URL. Saved state lives in [FeedSourcesViewModel] which writes
 * directly through to DataStore for every change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedSourcesScreen(
    onBack: () -> Unit,
    vm: FeedSourcesViewModel = hiltViewModel(),
) {
    // Curated styles swap only the chrome; the config state and save calls
    // below stay the legacy implementation.
    val curatedLook = com.pockethub.ui.theme.currentStyleLook()
    if (curatedLook != null) {
        com.pockethub.ui.curated.CuratedFeedSourcesScreen(
            look = curatedLook,
            onBack = onBack,
            vm = vm,
        )
        return
    }
    val trendingCfg by vm.trendingConfig.collectAsState()
    val featuredCfg by vm.featuredConfig.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.feed_sources), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding(),
        ) {
            Text(
                stringResource(R.string.feed_sources_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            )

            SectionHeader(stringResource(R.string.section_trending))
            SourceGroup(
                tab = FeedTab.TRENDING,
                config = trendingCfg,
                options = FeedSourceOption.optionsFor(FeedTab.TRENDING),
                onSelect = { src -> vm.selectSource(FeedTab.TRENDING, src, "") },
                onGithubOptionsChange = { sort, min, max, archived -> vm.setGithubOptions(FeedTab.TRENDING, sort, min, max, archived) },
                onReset = { vm.resetTab(FeedTab.TRENDING) },
            )

            Spacer(Modifier.height(8.dp))
            SectionHeader(stringResource(R.string.section_featured))
            SourceGroup(
                tab = FeedTab.FEATURED,
                config = featuredCfg,
                options = FeedSourceOption.optionsFor(FeedTab.FEATURED),
                onSelect = { src -> vm.selectSource(FeedTab.FEATURED, src, "") },
                onGithubOptionsChange = { sort, min, max, archived -> vm.setGithubOptions(FeedTab.FEATURED, sort, min, max, archived) },
                onReset = { vm.resetTab(FeedTab.FEATURED) },
            )

            // The Following tab has exactly one practical public source
            // (GitHub events), so it intentionally has no settings section here.

            Spacer(Modifier.height(80.dp))
        }
    }
}
@Composable
private fun SourceGroup(
    tab: FeedTab,
    config: FeedSourceConfig,
    options: List<FeedSourceOption>,
    onSelect: (FeedSourceOption) -> Unit,
    onGithubOptionsChange: (String, Int, Int, Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val selected = FeedSourceOption.fromId(config.sourceId)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        options.forEach { option ->
            val isCurrent = option == selected
            val icon = when (option) {
                FeedSourceOption.GITHUB_SEARCH         -> Icons.Outlined.Storage
                FeedSourceOption.GITHUB_TRENDING_API   -> Icons.Outlined.Public
                FeedSourceOption.TRENDSHIFT            -> Icons.AutoMirrored.Outlined.TrendingUp
                FeedSourceOption.HACKER_NEWS_SHOWHN   -> Icons.Outlined.Public
                FeedSourceOption.NPM_REGISTRY          -> Icons.Outlined.Storage
                FeedSourceOption.LOBSTERS              -> Icons.Outlined.Public
                FeedSourceOption.REDDIT_TOP           -> Icons.Outlined.Public
                FeedSourceOption.GITHUB_EVENTS        -> Icons.Outlined.Storage
                FeedSourceOption.KOMI_TOP_CHARTS      -> Icons.Outlined.Leaderboard
                FeedSourceOption.KOMI_DISCOVER        -> Icons.Outlined.Explore
            }
            Card(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isCurrent) MaterialTheme.colorScheme.surfaceVariant
                    else MaterialTheme.colorScheme.surface,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable { onSelect(option) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            optionDisplayName(option),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            optionDescription(option),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    RadioButton(
                        selected = isCurrent,
                        onClick = { onSelect(option) },
                    )
                }

                if (option == FeedSourceOption.GITHUB_SEARCH && isCurrent) {
                    GithubSourceOptions(
                        config = config,
                        onChange = onGithubOptionsChange,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onReset) {
                Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.feed_sources_reset), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun GithubSourceOptions(
    config: FeedSourceConfig,
    onChange: (String, Int, Int, Boolean) -> Unit,
) {
    var minStars by rememberSaveable(config.sourceId, config.githubMinStars, config.githubMaxStars) {
        mutableStateOf(config.githubMinStars.toString())
    }
    var maxStars by rememberSaveable(config.sourceId, config.githubMinStars, config.githubMaxStars) {
        mutableStateOf(config.githubMaxStars.toString())
    }
    val parsedMin = minStars.toIntOrNull()?.coerceAtLeast(0)
    val parsedMax = maxStars.toIntOrNull()?.coerceAtLeast(0)
    val canApply = parsedMin != null && parsedMax != null && parsedMax >= parsedMin

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.github_source_options),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "stars" to R.string.github_sort_stars,
                "forks" to R.string.github_sort_forks,
                "updated" to R.string.github_sort_updated,
            ).forEach { (value, label) ->
                FilterChip(
                    selected = config.githubSort == value,
                    onClick = {
                        onChange(
                            value,
                            config.githubMinStars,
                            config.githubMaxStars,
                            config.githubIncludeArchived,
                        )
                    },
                    label = { Text(stringResource(label), style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minStars,
                onValueChange = { minStars = it.filter { ch -> ch.isDigit() } },
                label = { Text(stringResource(R.string.github_min_stars)) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = maxStars,
                onValueChange = { maxStars = it.filter { ch -> ch.isDigit() } },
                label = { Text(stringResource(R.string.github_max_stars)) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = config.githubIncludeArchived,
                onCheckedChange = { checked ->
                    onChange(
                        config.githubSort,
                        parsedMin ?: config.githubMinStars,
                        parsedMax ?: config.githubMaxStars,
                        checked,
                    )
                },
            )
            Text(
                stringResource(R.string.github_include_archived),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            TextButton(
                onClick = {
                    onChange(
                        config.githubSort,
                        parsedMin ?: config.githubMinStars,
                        parsedMax ?: config.githubMaxStars,
                        config.githubIncludeArchived,
                    )
                },
                enabled = canApply,
            ) {
                Text(stringResource(R.string.action_apply))
            }
        }
    }
}

@Composable
internal fun optionDisplayName(option: FeedSourceOption): String = when (option) {
    FeedSourceOption.GITHUB_SEARCH         -> stringResource(R.string.source_name_github_search)
    FeedSourceOption.GITHUB_TRENDING_API   -> stringResource(R.string.source_name_github_trending_api)
    FeedSourceOption.TRENDSHIFT            -> stringResource(R.string.source_name_trendshift)
    FeedSourceOption.HACKER_NEWS_SHOWHN   -> stringResource(R.string.source_name_hn_showhn)
    FeedSourceOption.NPM_REGISTRY          -> stringResource(R.string.source_name_npm_registry)
    FeedSourceOption.LOBSTERS              -> stringResource(R.string.source_name_lobsters)
    FeedSourceOption.REDDIT_TOP           -> stringResource(R.string.source_name_reddit_top)
    FeedSourceOption.GITHUB_EVENTS        -> stringResource(R.string.source_name_github_events)
    FeedSourceOption.KOMI_TOP_CHARTS      -> stringResource(R.string.source_name_komi)
    FeedSourceOption.KOMI_DISCOVER        -> stringResource(R.string.source_name_komi_feed)
}

@Composable
internal fun optionDescription(option: FeedSourceOption): String = when (option) {
    FeedSourceOption.GITHUB_SEARCH         -> stringResource(R.string.source_desc_github_search)
    FeedSourceOption.GITHUB_TRENDING_API   -> stringResource(R.string.source_desc_github_trending_api)
    FeedSourceOption.TRENDSHIFT            -> stringResource(R.string.source_desc_trendshift)
    FeedSourceOption.HACKER_NEWS_SHOWHN   -> stringResource(R.string.source_desc_hn_showhn)
    FeedSourceOption.NPM_REGISTRY          -> stringResource(R.string.source_desc_npm_registry)
    FeedSourceOption.LOBSTERS              -> stringResource(R.string.source_desc_lobsters)
    FeedSourceOption.REDDIT_TOP           -> stringResource(R.string.source_desc_reddit_top)
    FeedSourceOption.GITHUB_EVENTS        -> stringResource(R.string.source_desc_github_events)
    FeedSourceOption.KOMI_TOP_CHARTS      -> stringResource(R.string.source_desc_komi)
    FeedSourceOption.KOMI_DISCOVER        -> stringResource(R.string.source_desc_komi_feed)
}
