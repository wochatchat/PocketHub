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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberContrastColor
import com.pockethub.ui.markdown.GitHubLinkNav
import com.pockethub.ui.markdown.rememberGitHubLinkHandler
import com.pockethub.ui.repo.CommitDetailViewModel
import com.pockethub.ui.repo.CommitPatchPreview
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import kotlinx.coroutines.launch

private val CommitInkBlue = Color(0xFF2563EB)

/**
 * Curated commit detail ("dossier" for Ink & Stone, "exhibit" for Jewel Serif
 * Night). Reuses [CommitDetailViewModel]; line comments reuse the same
 * repository dialog pattern as the issue detail sheet.
 */
@Composable
fun CuratedCommitDetailScreen(
    owner: String,
    repo: String,
    sha: String,
    look: StyleLook,
    onNavigateToUser: (String) -> Unit,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToFile: (String, String, String, String?) -> Unit,
    onNavigateToRepoTab: (String, String, String?) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToCommit: (String, String, String) -> Unit,
    onBack: () -> Unit,
    vm: CommitDetailViewModel,
    downloadVm: com.pockethub.ui.download.DownloadViewModel,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val margin = look.metrics.margin
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    val commit by vm.commit.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val commentsError by vm.commentsError.collectAsStateWithLifecycle()
    val commentsLoading by vm.isLoadingComments.collectAsStateWithLifecycle()
    val hasMoreComments by vm.hasMoreComments.collectAsStateWithLifecycle()
    val readRevision by vm.readRevision.collectAsStateWithLifecycle()
    val commentError by vm.commentError.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val repoInfo by vm.repoInfo.collectAsStateWithLifecycle()
    val isReverting by vm.isReverting.collectAsStateWithLifecycle()
    val isSendingComment by vm.isSendingComment.collectAsStateWithLifecycle()

    var commentsRequested by rememberSaveable(owner, repo, sha) { mutableStateOf(false) }
    var commentDraft by rememberSaveable(owner, repo, sha) { mutableStateOf("") }
    var pendingFile by rememberSaveable(owner, repo, sha) { mutableStateOf<String?>(null) }
    var pendingLine by rememberSaveable(owner, repo, sha) { mutableStateOf<Int?>(null) }
    var lineDraft by rememberSaveable(owner, repo, sha) { mutableStateOf("") }
    var showRevertDialog by rememberSaveable(owner, repo, sha) { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var expandedFiles by remember { mutableStateOf<Set<String>>(emptySet()) }

    val showLoading = isLoading && commit == null
    val showError = commit == null && error != null
    val revertEnabled = commit?.parents?.isNotEmpty() == true && repoInfo?.permissions?.push == true

    LaunchedEffect(owner, repo, sha) { vm.load(owner, repo, sha) }
    LaunchedEffect(owner, repo, sha, commentsRequested, readRevision) {
        if (commentsRequested) vm.loadComments()
    }
    LaunchedEffect(actionMessage) {
        actionMessage?.let { notice = it; vm.clearActionMessage() }
    }
    LaunchedEffect(commentError) {
        commentError?.let { notice = it; vm.clearCommentError() }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(2600)
            notice = null
        }
    }

    val onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit =
        rememberGitHubLinkHandler(
            GitHubLinkNav(
                owner = owner,
                repo = repo,
                onRepo = onNavigateToRepoTab,
                onFile = onNavigateToFile,
                onIssue = onNavigateToIssue,
                onPull = onNavigateToPR,
                onCommit = onNavigateToCommit,
                onUser = onNavigateToUser,
                onDownload = { url, fileName ->
                    downloadVm.enqueue(
                        com.pockethub.data.download.DownloadManager.EnqueueRequest(
                            url = url,
                            fileName = fileName,
                            contentType = com.pockethub.ui.repo.guessAssetMime(fileName),
                            sizeBytes = 0L,
                            repoKey = "$owner/$repo",
                            releaseTag = "",
                        )
                    )
                },
            ),
        )

    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        LazyColumn(
            state = rememberRestorableListState(contentReady = commit != null),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            curatedCommitItems(
                look = look, owner = owner, repo = repo, sha = sha, vm = vm,
                commit = commit, error = error, comments = comments, commentsError = commentsError,
                commentsLoading = commentsLoading, hasMoreComments = hasMoreComments,
                commentDraft = commentDraft, isSendingComment = isSendingComment,
                showLoading = showLoading, showError = showError,
                expandedFiles = expandedFiles,
                onToggleFile = { name ->
                    expandedFiles = if (name in expandedFiles) expandedFiles - name else expandedFiles + name
                },
                onBack = { Haptics.tick(view); onBack() },
                onNavigateToUser = onNavigateToUser,
                onLinkClick = onLinkClick,
                onOpenBrowser = {
                    val url = commit?.htmlUrl ?: "https://github.com/$owner/$repo/commit/$sha"
                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                },
                onRevertClick = { showRevertDialog = true },
                revertEnabled = revertEnabled,
                isReverting = isReverting,
                onLineComment = { file, line ->
                    pendingFile = file
                    pendingLine = line
                    lineDraft = ""
                },
                onLoadMoreComments = { vm.loadMoreComments() },
                onRetryComments = { vm.retryComments() },
                onDraftChange = { commentDraft = it },
                onSubmitComment = { body -> vm.postComment(owner, repo, sha, body) { commentDraft = "" } },
                requestComments = { commentsRequested = true },
            )
        }
        notice?.let { message ->
            CuratedCommitToast(look = look, message = message)
        }
    }

    val commentFile = pendingFile
    val commentLine = pendingLine
    if (commentFile != null && commentLine != null) {
        CuratedCommitLineCommentSheet(
            look = look,
            filename = commentFile,
            line = commentLine,
            body = lineDraft,
            onBodyChange = { lineDraft = it },
            onDismiss = { pendingLine = null },
            onSubmit = { body ->
                vm.postLineComment(owner, repo, sha, commentFile, commentLine, body) {
                    pendingLine = null
                    lineDraft = ""
                }
            },
        )
    }

    if (showRevertDialog) {
        val parentSha = commit?.parents?.firstOrNull()?.sha.orEmpty()
        CuratedSheet(look = look, onDismiss = { if (!isReverting) showRevertDialog = false }) {
            CuratedSheetTitle(look, stringResource(R.string.cd_revert_title))
            Text(
                stringResource(R.string.cd_revert_message),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(8.dp))
            MonoLabel(
                stringResource(R.string.cd_revert_target, sha.take(7), parentSha.take(7).ifEmpty { "?" }),
                pal.secondary,
                size = 12,
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_cancel),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { if (!isReverting) showRevertDialog = false },
                )
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.cd_revert_confirm),
                    primary = true,
                    enabled = !isReverting && parentSha.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        scope.launch {
                            val err = vm.revert(owner, repo, sha)
                            showRevertDialog = false
                            notice = err ?: context.getString(R.string.cd_revert_success)
                        }
                    },
                )
            }
        }
    }
}

// ── List body ────────────────────────────────────────────────────────────────

private fun LazyListScope.curatedCommitItems(
    look: StyleLook,
    owner: String,
    repo: String,
    sha: String,
    vm: CommitDetailViewModel,
    commit: GitHubApi.CommitDetail?,
    error: String?,
    comments: List<GitHubApi.CommitComment>,
    commentsError: String?,
    commentsLoading: Boolean,
    hasMoreComments: Boolean,
    commentDraft: String,
    isSendingComment: Boolean,
    showLoading: Boolean,
    showError: Boolean,
    expandedFiles: Set<String>,
    onToggleFile: (String) -> Unit,
    onBack: () -> Unit,
    onNavigateToUser: (String) -> Unit,
    onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit,
    onOpenBrowser: () -> Unit,
    onRevertClick: () -> Unit,
    revertEnabled: Boolean,
    isReverting: Boolean,
    onLineComment: (String, Int) -> Unit,
    onLoadMoreComments: () -> Unit,
    onRetryComments: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSubmitComment: (String) -> Unit,
    requestComments: () -> Unit,
) {
    val pal = look.palette
    val margin = look.metrics.margin

    item(key = "cc_header") {
        CuratedCommitHeader(
            look = look, owner = owner, repo = repo, sha = sha, commit = commit,
            revertEnabled = revertEnabled, isReverting = isReverting,
            onBack = onBack, onRevertClick = onRevertClick, onOpenBrowser = onOpenBrowser,
        )
    }

    if (showLoading) {
        item(key = "cc_loading") {
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = pal.ink)
            }
        }
    }

    if (showError) {
        item(key = "cc_error") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.loading_failed), style = MaterialTheme.typography.titleMedium, color = pal.ink)
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = pal.secondary)
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_retry),
                    primary = true,
                    onClick = { vm.retry(owner, repo, sha) },
                )
            }
        }
    }

    if (commit == null) return

    item(key = "cc_message") {
        CuratedCommitMessageTile(look = look, commit = commit, sha = sha, onNavigateToUser = onNavigateToUser)
    }

    if (commit.files.isNotEmpty()) {
        item(key = "cc_files_heading") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 6.dp)) {
                Hairline(color = pal.rule)
                Spacer(Modifier.height(12.dp))
                Eyebrow(stringResource(R.string.commit_files_changed, commit.files.size), pal.secondary)
            }
        }
        items(commit.files, key = { "cc_file-${it.filename}" }, contentType = { "commit-file" }) { file ->
            CuratedCommitFileCard(
                look = look,
                file = file,
                expanded = file.filename in expandedFiles,
                onToggle = { onToggleFile(file.filename) },
                onLineComment = { line -> onLineComment(file.filename, line) },
            )
        }
    }

    item(key = "cc_comments_heading") {
        LaunchedEffect(Unit) { requestComments() }
        Column(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 6.dp)) {
            Hairline(color = pal.rule)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(stringResource(R.string.commit_comments, comments.size), pal.secondary)
                if (commentsLoading && comments.isEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(Modifier.size(13.dp), strokeWidth = 2.dp, color = pal.ink)
                }
            }
        }
    }

    if (commentsError != null && comments.isEmpty()) {
        item(key = "cc_comments_error") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = margin),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(commentsError, style = MaterialTheme.typography.bodySmall, color = pal.secondary)
                CuratedSheetButton(look = look, label = stringResource(R.string.action_retry), primary = false, onClick = onRetryComments)
            }
        }
    } else if (comments.isEmpty() && !commentsLoading) {
        item(key = "cc_comments_empty") {
            Text(
                stringResource(R.string.commit_no_comments),
                Modifier.padding(horizontal = margin, vertical = 10.dp),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
            )
        }
    }
    items(comments, key = { "cc_comment-${it.id}" }, contentType = { "commit-comment" }) { comment ->
        CuratedCommitCommentTile(
            look = look, comment = comment, owner = owner, repo = repo,
            onNavigateToUser = onNavigateToUser, onLinkClick = onLinkClick,
        )
    }
    if (commentsError != null && comments.isNotEmpty()) {
        item(key = "cc_comments_partial_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(commentsError, style = MaterialTheme.typography.bodySmall, color = pal.secondary)
                CuratedSheetButton(look = look, label = stringResource(R.string.action_retry), primary = false, onClick = onRetryComments)
            }
        }
    }
    if (hasMoreComments && commentsError == null) {
        item(key = "cc_comments_more") {
            Row(Modifier.fillMaxWidth().padding(horizontal = margin), horizontalArrangement = Arrangement.Center) {
                if (commentsLoading) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = pal.ink)
                } else {
                    CuratedSheetButton(look = look, label = stringResource(R.string.load_more_comments), primary = false, onClick = onLoadMoreComments)
                }
            }
        }
    }

    item(key = "cc_comment_composer") {
        CuratedCommitCommentComposer(
            look = look, draft = commentDraft, isSending = isSendingComment,
            onDraftChange = onDraftChange, onSubmit = onSubmitComment,
        )
    }
}

// ── Masthead ─────────────────────────────────────────────────────────────────

@Composable
private fun CuratedCommitHeader(
    look: StyleLook,
    owner: String,
    repo: String,
    sha: String,
    commit: GitHubApi.CommitDetail?,
    revertEnabled: Boolean,
    isReverting: Boolean,
    onBack: () -> Unit,
    onRevertClick: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = look.metrics.margin)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CuratedCommitCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack)
            Spacer(Modifier.weight(1f))
            Eyebrow("$owner/$repo", pal.secondary)
            Spacer(Modifier.width(10.dp))
            CuratedCommitCircleButton(
                look,
                Icons.Outlined.UnfoldLess,
                stringResource(R.string.cd_revert),
                onRevertClick,
                enabled = revertEnabled && !isReverting,
                busy = isReverting,
            )
            Spacer(Modifier.width(8.dp))
            CuratedCommitCircleButton(
                look,
                Icons.AutoMirrored.Outlined.OpenInNew,
                stringResource(R.string.cd_open_in_browser),
                onOpenBrowser,
            )
        }
        Spacer(Modifier.height(if (jewel) 18.dp else 14.dp))
        if (jewel) {
            JewelHeadline(
                lead = "Commit ",
                payload = sha.take(7),
                payloadColor = pal.jewels[1],
                color = pal.ink,
                size = 30,
                maxLines = 1,
            )
        } else {
            InkDisplay(sha.take(7), pal.ink, size = 34, maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(64.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(CommitInkBlue))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val login = commit?.author?.login
            if (commit?.author?.avatarUrl != null) {
                PhAsyncImage(
                    model = commit?.author?.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .then(if (login != null) Modifier.clickable { } else Modifier),
                )
                Spacer(Modifier.width(6.dp))
            }
            MonoLabel(login ?: commit?.commit?.author?.name ?: stringResource(R.string.unknown), pal.secondary, size = 11)
            Spacer(Modifier.width(8.dp))
            commit?.stats?.let { stats ->
                MonoLabel("+${stats.additions}", pal.secondary, size = 11)
                Spacer(Modifier.width(4.dp))
                MonoLabel("−${stats.deletions}", pal.secondary, size = 11)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun CuratedCommitCircleButton(
    look: StyleLook,
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = pal.ink)
        } else {
            Icon(icon, contentDescription = description, tint = if (enabled) pal.ink else pal.tertiary, modifier = Modifier.size(18.dp))
        }
    }
}

// ── Tiles ────────────────────────────────────────────────────────────────────

@Composable
private fun CuratedCommitMessageTile(
    look: StyleLook,
    commit: GitHubApi.CommitDetail,
    sha: String,
    onNavigateToUser: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(pal.plate)
                .padding(look.metrics.platePadding),
        ) {
            if (jewel) {
                Eyebrow("commit", pal.tertiary)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = commit.commit?.message?.substringBefore("\n") ?: "",
                style = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.Bold,
                    fontSize = if (jewel) 21.sp else 18.sp,
                    lineHeight = if (jewel) 27.sp else 25.sp,
                    color = pal.ink,
                ),
            )
            val body = commit.commit?.message?.substringAfter("\n", "")?.trim().orEmpty()
            if (body.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = body,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
                )
            }
            Spacer(Modifier.height(12.dp))
            Hairline(color = pal.rule)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonoLabel(sha.take(7), pal.secondary, size = 11)
                commit.parents.firstOrNull()?.let { parent ->
                    Spacer(Modifier.width(8.dp))
                    MonoLabel("← ${parent.sha.take(7)}", pal.tertiary, size = 11)
                }
            }
        }
    }
}

@Composable
private fun CuratedCommitFileCard(
    look: StyleLook,
    file: GitHubApi.CommitDetail.CommitFile,
    expanded: Boolean,
    onToggle: () -> Unit,
    onLineComment: (Int) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    val statusTone = when (file.status) {
        "added" -> if (jewel) pal.jewels[0] else Color(0xFF16A34A)
        "removed" -> if (jewel) pal.jewels[3] else Color(0xFFDC2626)
        "renamed" -> if (jewel) pal.jewels[2] else Color(0xFFD97706)
        else -> if (jewel) pal.jewels[1] else CommitInkBlue
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(pal.plate)
                .clickable(enabled = file.patch != null, onClick = onToggle)
                .padding(look.metrics.platePadding),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(statusTone))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        file.filename,
                        style = TextStyle(fontFamily = com.pockethub.ui.theme.MonoFamily, fontSize = 12.sp, lineHeight = 17.sp, color = pal.ink),
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (file.status == "renamed" && !file.previousFilename.isNullOrBlank()) {
                        MonoLabel("← ${file.previousFilename}", pal.tertiary, size = 10)
                    }
                }
                Spacer(Modifier.width(8.dp))
                MonoLabel("+${file.additions}", if (jewel) pal.jewels[0] else Color(0xFF16A34A), size = 11)
                Spacer(Modifier.width(6.dp))
                MonoLabel("−${file.deletions}", if (jewel) pal.jewels[3] else Color(0xFFDC2626), size = 11)
                if (file.patch != null) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        if (expanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                        contentDescription = null,
                        tint = pal.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                if (file.patch != null) {
                    CommitPatchPreview(file.patch, onLineComment)
                } else {
                    Text(
                        stringResource(R.string.commit_no_diff),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary),
                    )
                }
            }
        }
    }
}

@Composable
private fun CuratedCommitCommentTile(
    look: StyleLook,
    comment: GitHubApi.CommitComment,
    owner: String,
    repo: String,
    onNavigateToUser: (String) -> Unit,
    onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    val login = comment.user?.login
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(pal.plate)
                .padding(look.metrics.platePadding),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment.user?.avatarUrl != null) {
                    PhAsyncImage(
                        model = comment.user.avatarUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .then(if (login != null) Modifier.clickable { onNavigateToUser(login) } else Modifier),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    login ?: stringResource(R.string.unknown),
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.ink),
                    modifier = if (login != null) Modifier.clickable { onNavigateToUser(login) } else Modifier,
                )
                Spacer(Modifier.width(8.dp))
                comment.path?.let { path ->
                    MonoLabel(path, pal.tertiary, size = 10, maxLines = 1)
                }
            }
            com.pockethub.ui.markdown.MarkdownText(
                markdown = comment.body,
                modifier = Modifier.fillMaxWidth(),
                repoContext = "$owner/$repo",
                onLinkClick = onLinkClick,
            )
        }
    }
}

@Composable
private fun CuratedCommitCommentComposer(
    look: StyleLook,
    draft: String,
    isSending: Boolean,
    onDraftChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).imePadding()) {
        if (jewel) {
            Eyebrow("comment", pal.tertiary)
            Spacer(Modifier.height(6.dp))
        }
        val fieldShape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
        BasicTextField(
            value = draft,
            onValueChange = onDraftChange,
            enabled = !isSending,
            textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.ink),
            cursorBrush = SolidColor(pal.ink),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(fieldShape)
                        .background(if (jewel) pal.plate else pal.well)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text(
                            stringResource(R.string.commit_comment_placeholder),
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.tertiary),
                        )
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (isSending) {
                CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = pal.ink)
                Spacer(Modifier.width(8.dp))
            }
            CuratedSheetButton(
                look = look,
                label = stringResource(R.string.commit_comment_send),
                primary = true,
                enabled = draft.isNotBlank() && !isSending,
                onClick = { if (draft.isNotBlank()) onSubmit(draft.trim()) },
            )
        }
    }
}

@Composable
private fun CuratedCommitLineCommentSheet(
    look: StyleLook,
    filename: String,
    line: Int,
    body: String,
    onBodyChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    CuratedSheet(look = look, onDismiss = onDismiss) {
        CuratedSheetTitle(look, stringResource(R.string.commit_line_comment_title, filename, line))
        val shape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
        BasicTextField(
            value = body,
            onValueChange = onBodyChange,
            textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.ink),
            cursorBrush = SolidColor(pal.ink),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(shape)
                        .background(if (jewel) pal.plate else pal.well)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) { inner() }
            },
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CuratedSheetButton(
                look = look,
                label = stringResource(R.string.action_cancel),
                primary = false,
                modifier = Modifier.weight(1f),
                onClick = onDismiss,
            )
            CuratedSheetButton(
                look = look,
                label = stringResource(R.string.action_save),
                primary = true,
                enabled = body.isNotBlank(),
                modifier = Modifier.weight(1f),
                onClick = { onSubmit(body.trim()) },
            )
        }
    }
}

/** One-line action toast, pinned above the navigation bar. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.CuratedCommitToast(look: StyleLook, message: String) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    Box(Modifier.fillMaxSize().padding(bottom = 28.dp), contentAlignment = Alignment.BottomCenter) {
        Text(
            message,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.onInverted),
            modifier = Modifier
                .clip(shape)
                .background(pal.inverted)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}
