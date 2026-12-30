package com.pockethub.ui.curated

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.data.model.Repository
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.SkeletonBox
import com.pockethub.ui.components.rememberRestorableScrollState
import com.pockethub.ui.markdown.LinkKind
import com.pockethub.ui.markdown.MarkdownText
import com.pockethub.ui.markdown.rememberImageResolver
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated repo overview tab (redesign v2).
 *
 * The legacy [com.pockethub.ui.repo.OverviewTab] keeps the same data pipes
 * (README fetch, translation toggle, link routing) but renders Material cards.
 * This renderer keeps the contract and swaps only the surface language:
 *
 *  - Ink & Stone: one white notebook plate with hairline rules, mono metric
 *    triple, README section on the canvas under a ruled eyebrow.
 *  - Jewel Serif Night: a jewel-tile info block (hue from the repo id) with a
 *    corner blob, serif owner line, white pill translation toggle, README on
 *    a dark plate.
 */
@Composable
fun CuratedRepoOverview(
    look: StyleLook,
    owner: String,
    repo: String,
    repoData: Repository?,
    readme: String?,
    isLoading: Boolean,
    isLoadingReadme: Boolean,
    readmeMissing: Boolean,
    translatedReadme: String?,
    showTranslated: Boolean,
    isTranslating: Boolean,
    translateTarget: String?,
    onToggleTranslation: () -> Unit,
    onTopicClick: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
) {
    if (isLoading && repoData == null) {
        CuratedOverviewSkeleton(look)
        return
    }
    val data = repoData ?: return
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val scroll = rememberRestorableScrollState(contentReady = true)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = look.metrics.margin)
            .padding(top = look.metrics.sectionGap, bottom = look.metrics.bottomInset + 24.dp),
        verticalArrangement = Arrangement.spacedBy(look.metrics.gridGap),
    ) {
        CuratedOverviewInfoCard(
            look = look,
            data = data,
            jewel = jewel,
            onTopicClick = onTopicClick,
            onNavigateToRepo = onNavigateToRepo,
            onLinkClick = onLinkClick,
        )

        val showReadmeSection = readme != null || isLoading || isLoadingReadme || (readmeMissing && repoData != null)
        if (showReadmeSection) {
            CuratedReadmeSection(
                look = look,
                owner = owner,
                repo = repo,
                repoData = data,
                readme = readme,
                isLoading = isLoading,
                isLoadingReadme = isLoadingReadme,
                translatedReadme = translatedReadme,
                showTranslated = showTranslated,
                isTranslating = isTranslating,
                translateTarget = translateTarget,
                onToggleTranslation = onToggleTranslation,
                onLinkClick = onLinkClick,
            )
        }
    }
}

@Composable
private fun CuratedOverviewSkeleton(look: StyleLook) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = look.metrics.margin, vertical = look.metrics.sectionGap),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SkeletonBox(Modifier.fillMaxWidth().height(120.dp), shape = RoundedCornerShape(look.shape.plate))
        SkeletonBox(Modifier.fillMaxWidth(0.55f).height(16.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.85f).height(13.dp))
        SkeletonBox(Modifier.fillMaxWidth().height(180.dp), shape = RoundedCornerShape(look.shape.plate))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CuratedOverviewInfoCard(
    look: StyleLook,
    data: Repository,
    jewel: Boolean,
    onTopicClick: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    val hueIndex = (data.id.hashCode().let { it xor (it ushr 16) } and 0x7fffffff)
    val hue = if (jewel) pal.jewelAt(hueIndex) else pal.well
    val hasForkChip = data.fork && data.parent != null
    val homepage = data.homepage?.takeIf { it.isNotBlank() }
    val license = data.license?.let { it.spdxId ?: it.name }?.takeIf { it.isNotBlank() }

    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(if (jewel) hue.copy(alpha = 0.22f) else pal.plate, cardShape)
                .then(if (jewel) Modifier else Modifier.border(1.dp, pal.rule, cardShape))
                .padding(look.metrics.platePadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── Owner row + copy pill ──
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(look.shape.pill))
                        .clickable {
                            Haptics.tick(view)
                            onLinkClick(
                                data.owner.htmlUrl ?: "https://github.com/${data.owner.login}",
                                LinkKind.GITHUB_USER,
                            )
                        },
                ) {
                    PhAsyncImage(
                        model = data.owner.avatarUrl,
                        contentDescription = data.owner.login,
                        modifier = Modifier.size(34.dp).clip(CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = data.owner.login,
                            style = TextStyle(
                                fontFamily = LexendFamily,
                                fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.Bold,
                                fontSize = 15.sp,
                                lineHeight = 19.sp,
                                color = pal.ink,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        MonoLabel(
                            text = data.fullName,
                            color = if (jewel) pal.ink.copy(alpha = 0.72f) else pal.secondary,
                            size = 10,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(look.shape.pill))
                        .then(if (jewel) Modifier.border(1.dp, pal.rule, RoundedCornerShape(look.shape.pill)) else Modifier)
                        .background(if (jewel) Color.Transparent else pal.well)
                        .clickable {
                            Haptics.tick(view)
                            val url = data.htmlUrl ?: "https://github.com/${data.fullName}"
                            clipboard.setText(AnnotatedString(url))
                            Toast.makeText(context, context.getString(R.string.copied_toast), Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(
                        stringResource(R.string.copy_address),
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (jewel) pal.ink else pal.secondary,
                        ),
                    )
                }
            }

            if (jewel) Hairline(Modifier.fillMaxWidth(), pal.rule)

            // ── Fork source chip ──
            if (hasForkChip) {
                val parent = data.parent!!
                val parentOwner = parent.owner.login
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(look.shape.pill))
                        .background(if (jewel) Color.Transparent else pal.well)
                        .then(if (jewel) Modifier.border(1.dp, pal.rule, RoundedCornerShape(look.shape.pill)) else Modifier)
                        .clickable {
                            Haptics.tick(view)
                            onNavigateToRepo(parentOwner, parent.name)
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        Icons.Outlined.CallSplit,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (jewel) pal.accent else pal.secondary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.repo_forked_from, "$parentOwner/${parent.name}"),
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = pal.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ── Homepage link ──
            if (homepage != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(look.shape.pill))
                        .clickable { onLinkClick(homepage, LinkKind.EXTERNAL) }
                        .padding(vertical = 2.dp),
                ) {
                    Icon(
                        Icons.Outlined.Language,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (jewel) pal.accent else pal.ink,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        homepage,
                        style = TextStyle(
                            fontFamily = LexendFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            color = if (jewel) pal.accent else pal.ink,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ── Meta: license / updated ──
            val metaParts = buildList {
                license?.let { add(it) }
                data.pushedAt?.let { iso ->
                    val ago = curatedAgo(iso)
                    if (ago.isNotBlank()) add(ago)
                }
            }
            if (metaParts.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    metaParts.forEachIndexed { i, part ->
                        if (i > 0) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.size(3.dp).clip(CircleShape).background(pal.tertiary))
                            Spacer(Modifier.width(8.dp))
                        }
                        MonoLabel(part, pal.secondary, size = 11)
                    }
                }
            }

            // ── Topics ──
            if (data.topics.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    data.topics.take(12).forEach { topic ->
                        Text(
                            topic,
                            style = TextStyle(
                                fontFamily = LexendFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                color = if (jewel) pal.ink else pal.secondary,
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(look.shape.pill))
                                .background(if (jewel) Color.Transparent else pal.well)
                                .then(if (jewel) Modifier.border(1.dp, pal.rule, RoundedCornerShape(look.shape.pill)) else Modifier)
                                .clickable { onTopicClick(topic) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    if (data.topics.size > 12) {
                        Text(
                            "+${data.topics.size - 12}",
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
                            modifier = Modifier.padding(vertical = 5.dp),
                        )
                    }
                }
            }
        }
        if (jewel && look.blobs.isNotEmpty()) {
            CornerBlob(
                style = look.blobAt(hueIndex),
                size = 26.dp,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 12.dp),
            )
        }
    }
}

@Composable
private fun CuratedReadmeSection(
    look: StyleLook,
    owner: String,
    repo: String,
    repoData: Repository,
    readme: String?,
    isLoading: Boolean,
    isLoadingReadme: Boolean,
    translatedReadme: String?,
    showTranslated: Boolean,
    isTranslating: Boolean,
    translateTarget: String?,
    onToggleTranslation: () -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val plateShape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)

    // Section head: ruled eyebrow + translation pill toggle.
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (jewel) pal.accent else pal.ink))
            Spacer(Modifier.width(7.dp))
            Eyebrow(stringResource(R.string.readme_title), if (jewel) pal.secondary else pal.ink)
        }
        if (readme != null && translateTarget != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isTranslating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.5.dp,
                        color = if (jewel) pal.accent else pal.ink,
                    )
                }
                CuratedTranslatePill(look, stringResource(R.string.translate_original), !showTranslated, !isTranslating) {
                    if (showTranslated) onToggleTranslation()
                }
                CuratedTranslatePill(look, stringResource(R.string.translate_translated), showTranslated, !isTranslating) {
                    if (!showTranslated) onToggleTranslation()
                }
            }
        }
    }

    val displayReadme = if (showTranslated && translatedReadme != null) translatedReadme else readme
    when {
        displayReadme != null -> {
            val imageResolver = rememberImageResolver("$owner/$repo", repoData.defaultBranch)
            val imageGallery = remember(displayReadme, repoData.defaultBranch) {
                Regex("""!\[[^\]]*\]\(\s*([^)\s]+)""")
                    .findAll(displayReadme)
                    .mapNotNull { m -> m.groupValues[1].takeIf { it.isNotBlank() } }
                    .map { imageResolver(it) }
                    .distinct()
                    .toList()
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(if (jewel) pal.plate else Color.White, plateShape)
                    .then(if (jewel) Modifier else Modifier.border(1.dp, pal.rule, plateShape))
                    .padding(horizontal = look.metrics.platePadding, vertical = look.metrics.platePadding),
            ) {
                MarkdownText(
                    markdown = displayReadme,
                    modifier = Modifier.fillMaxWidth(),
                    repoContext = "$owner/$repo",
                    defaultBranch = repoData.defaultBranch,
                    onLinkClick = onLinkClick,
                    imageGallery = imageGallery,
                )
            }
        }
        isLoadingReadme -> {
            Column(
                Modifier.fillMaxWidth().background(if (jewel) pal.plate else Color.White, plateShape)
                    .padding(look.metrics.platePadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SkeletonBox(Modifier.fillMaxWidth(0.9f).height(13.dp))
                SkeletonBox(Modifier.fillMaxWidth().height(13.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.75f).height(13.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.6f).height(110.dp))
                SkeletonBox(Modifier.fillMaxWidth(0.85f).height(13.dp))
            }
        }
        isLoading -> {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 1.5.dp,
                    color = if (jewel) pal.accent else pal.ink,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.readme_loading),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.5.sp, color = pal.secondary),
                )
            }
        }
        else -> {
            Column(
                Modifier.fillMaxWidth().background(if (jewel) pal.plate else Color.White, plateShape)
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(32.dp),
                    tint = pal.tertiary,
                )
                Text(
                    stringResource(R.string.readme_empty),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
                )
            }
        }
    }
}

/** Translation toggle capsule: selected = inverted block, idle = hairline outline. */
@Composable
private fun CuratedTranslatePill(
    look: StyleLook,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = when {
        selected && jewel -> pal.inverted
        selected -> pal.inverted
        jewel -> Color.Transparent
        else -> pal.well
    }
    val fg = when {
        selected -> pal.onInverted
        jewel -> pal.secondary
        else -> pal.secondary
    }
    Box(
        Modifier
            .clip(shape)
            .background(bg, shape)
            .then(
                if (!selected && jewel) Modifier.border(1.dp, pal.rule, shape)
                else if (!selected) Modifier.border(1.dp, pal.rule, shape)
                else Modifier
            )
            .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null) { onClick() }
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                color = if (enabled) fg else fg.copy(alpha = 0.5f),
            ),
        )
    }
}
