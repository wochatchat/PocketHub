package com.pockethub.ui.curated

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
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
import com.pockethub.ui.components.CommentItem
import com.pockethub.ui.components.CommentUiState
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.IssueEventRow as SharedIssueEventRow
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.components.LoginReason
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberContrastColor
import com.pockethub.ui.components.rememberGuestGuard
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.download.DownloadViewModel
import com.pockethub.ui.markdown.GitHubLinkNav
import com.pockethub.ui.markdown.LinkKind
import com.pockethub.ui.markdown.MarkdownText
import com.pockethub.ui.markdown.rememberGitHubLinkHandler
import com.pockethub.ui.repo.ChecksCard
import com.pockethub.ui.repo.CommentInput
import com.pockethub.ui.repo.DeleteCommentConfirmDialog
import com.pockethub.ui.repo.DeleteInlineConfirmDialog
import com.pockethub.ui.repo.EditCommentDialog
import com.pockethub.ui.repo.EditInlineCommentDialog
import com.pockethub.ui.repo.FileDiffItem
import com.pockethub.ui.repo.MergeDialog
import com.pockethub.ui.repo.MergeWarningDialog
import com.pockethub.ui.repo.PullRequestDetailViewModel
import com.pockethub.ui.repo.ReviewEvent
import com.pockethub.ui.repo.ReviewItem
import com.pockethub.ui.repo.ReviewSheet
import com.pockethub.ui.repo.SectionError
import com.pockethub.ui.repo.AddReviewerSheet
import com.pockethub.ui.repo.ThreadState
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.semanticColors
import kotlinx.coroutines.launch
import java.text.DateFormat

/**
 * Curated (Ink & Stone / Jewel Serif Night) rendering of the pull-request
 * detail screen. Reuses the legacy PullRequestDetailViewModel and every
 * legacy sub-composable (diff cards, review rows, checks banner, dialogs) —
 * only the screen chrome, the summary plate and the comments chrome are
 * restyled. Same shape as CuratedIssueDetail: state is collected in the
 * @Composable body and the LazyColumn body is a non-composable LazyListScope
 * extension that receives everything as parameters.
 */
@Composable
fun CuratedPullRequestScreen(
    owner: String,
    repo: String,
    prNumber: Int,
    look: StyleLook,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToFile: (String, String, String, String?) -> Unit,
    onNavigateToRepoTab: (String, String, String?) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToCommit: (String, String, String) -> Unit,
    onBack: () -> Unit,
    vm: PullRequestDetailViewModel,
    downloadVm: DownloadViewModel,
) {
    val pal = look.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dateFmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    val pr by vm.pr.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val reviews by vm.reviews.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val reviewComments by vm.reviewComments.collectAsStateWithLifecycle()
    val filesError by vm.filesError.collectAsStateWithLifecycle()
    val isLoadingFiles by vm.isLoadingFiles.collectAsStateWithLifecycle()
    val reviewsError by vm.reviewsError.collectAsStateWithLifecycle()
    val isLoadingReviews by vm.isLoadingReviews.collectAsStateWithLifecycle()
    val reviewCommentsError by vm.reviewCommentsError.collectAsStateWithLifecycle()
    val threadsError by vm.threadsError.collectAsStateWithLifecycle()
    val commentsError by vm.commentsError.collectAsStateWithLifecycle()
    val isLoadingComments by vm.isLoadingComments.collectAsStateWithLifecycle()
    val hasMoreComments by vm.hasMoreComments.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val eventsError by vm.eventsError.collectAsStateWithLifecycle()
    val isLoadingEvents by vm.isLoadingEvents.collectAsStateWithLifecycle()
    val isSendingLineComment by vm.isSendingLineComment.collectAsStateWithLifecycle()
    val checkRuns by vm.checkRuns.collectAsStateWithLifecycle()
    val checkSummary = remember(checkRuns) { vm.summarize(checkRuns) }
    val isRefreshingCheckRuns by vm.isLoadingCheckRuns.collectAsStateWithLifecycle()
    val threadState by vm.threadState.collectAsStateWithLifecycle()
    val busyReviewComments by vm.busyReviewComments.collectAsStateWithLifecycle()
    val viewerLogin by vm.currentLogin.collectAsStateWithLifecycle()
    val commentsByPath = remember(reviewComments) { reviewComments.groupBy { it.path } }
    val diffThreads = remember(threadState) { threadState.mapValues { ThreadState(it.value.threadId, it.value.isResolved) } }
    val eventGroups = remember(events) { events.chunked(8) }
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val isMerging by vm.isMerging.collectAsStateWithLifecycle()
    val mergeResult by vm.mergeResult.collectAsStateWithLifecycle()
    val isSendingReview by vm.isSendingReview.collectAsStateWithLifecycle()
    val reviewResult by vm.reviewResult.collectAsStateWithLifecycle()
    val isSendingComment by vm.isSendingComment.collectAsStateWithLifecycle()
    val commentError by vm.commentError.collectAsStateWithLifecycle()
    val isTogglingState by vm.isTogglingState.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val reviewerWorking by vm.reviewerWorking.collectAsStateWithLifecycle()
    val reviewerError by vm.reviewerError.collectAsStateWithLifecycle()
    val readRevision by vm.readRevision.collectAsStateWithLifecycle()
    val isGuest = LocalGuestMode.current
    val guestGuard = rememberGuestGuard()

    var filesRequested by rememberSaveable(owner, repo, prNumber) { mutableStateOf(false) }
    var reviewsRequested by rememberSaveable(owner, repo, prNumber) { mutableStateOf(false) }
    var commentsRequested by rememberSaveable(owner, repo, prNumber) { mutableStateOf(false) }
    var eventsRequested by rememberSaveable(owner, repo, prNumber) { mutableStateOf(false) }

    LaunchedEffect(owner, repo, prNumber) {
        vm.loadPullRequest(owner, repo, prNumber)
    }
    LaunchedEffect(owner, repo, prNumber, filesRequested, reviewsRequested, commentsRequested, eventsRequested, readRevision) {
        if (filesRequested) vm.loadFiles()
        if (reviewsRequested) vm.loadReviews()
        if (commentsRequested) vm.loadComments()
        if (eventsRequested) vm.loadEvents()
    }

    var showMergeDialog by remember { mutableStateOf(false) }
    var showMergeWarningDialog by remember { mutableStateOf(false) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showAddReviewer by remember { mutableStateOf(false) }
    var reviewEvent by remember { mutableStateOf(ReviewEvent.APPROVE) }
    var editingCommentId by remember { mutableStateOf<Long?>(null) }
    var editingBody by remember { mutableStateOf("") }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var editingInlineId by remember { mutableStateOf<Long?>(null) }
    var editingInlineBody by remember { mutableStateOf("") }
    var pendingDeleteInlineId by remember { mutableStateOf<Long?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mergeResult) {
        mergeResult?.let { notice = it; vm.clearMergeResult() }
    }
    LaunchedEffect(reviewResult) {
        reviewResult?.let { notice = it; vm.clearReviewResult() }
    }
    LaunchedEffect(commentError) {
        commentError?.let { notice = it; vm.clearCommentError() }
    }
    LaunchedEffect(inlineCommentError) {
        inlineCommentError?.let { notice = it; vm.clearInlineCommentError() }
    }
    LaunchedEffect(actionMessage) {
        actionMessage?.let { notice = it; vm.clearActionMessage() }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(2600)
            notice = null
        }
    }

    val onLinkClick: (String, LinkKind) -> Unit =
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
            state = rememberRestorableListState(contentReady = pr != null),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            curatedPrItems(
                look = look, owner = owner, repo = repo, prNumber = prNumber,
                vm = vm, pr = pr, error = error, isLoading = isLoading,
                files = files, filesError = filesError, isLoadingFiles = isLoadingFiles,
                reviews = reviews, reviewsError = reviewsError, isLoadingReviews = isLoadingReviews,
                comments = comments, commentsError = commentsError, isLoadingComments = isLoadingComments,
                hasMoreComments = hasMoreComments, reviewCommentsError = reviewCommentsError,
                threadsError = threadsError, events = events, eventsError = eventsError,
                isLoadingEvents = isLoadingEvents, eventGroups = eventGroups,
                commentsByPath = commentsByPath, diffThreads = diffThreads,
                checkRuns = checkRuns, checkSummary = checkSummary,
                isRefreshingCheckRuns = isRefreshingCheckRuns,
                isSendingLineComment = isSendingLineComment, isSendingReview = isSendingReview,
                isSendingComment = isSendingComment, isTogglingState = isTogglingState,
                viewerLogin = viewerLogin, busyReviewComments = busyReviewComments,
                readRevision = readRevision, isGuest = isGuest, guestGuard = guestGuard,
                onBack = onBack, onNavigateToUser = onNavigateToUser, onLinkClick = onLinkClick,
                dateFmt = dateFmt,
                onFilesRequested = { filesRequested = true },
                onReviewsRequested = { reviewsRequested = true },
                onCommentsRequested = { commentsRequested = true },
                onEventsRequested = { eventsRequested = true },
                onEditComment = { id, body -> editingCommentId = id; editingBody = body },
                onDeleteComment = { id -> pendingDeleteId = id },
                onEditInline = { id, body -> editingInlineId = id; editingInlineBody = body },
                onDeleteInline = { id -> pendingDeleteInlineId = id },
                onNotice = { notice = it },
                onOpenMerge = { showMergeDialog = true },
                onOpenMergeWarning = { showMergeWarningDialog = true },
                onOpenReview = { event -> reviewEvent = event; showReviewDialog = true },
                onOpenAddReviewer = { showAddReviewer = true },
                onCopyToClipboard = { text ->
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("comment", text))
                    scope.launch { notice = "Copied" }
                },
            )
        }

        notice?.let { message -> CuratedPrToast(look, message) }
    }

    if (showAddReviewer) {
        AddReviewerSheet(
            working = reviewerWorking,
            error = reviewerError,
            onDismiss = { showAddReviewer = false },
            onSubmit = { vm.requestReviewers(owner, repo, prNumber, it) },
        )
    }
    if (showMergeDialog) {
        MergeDialog(
            prNumber = pr?.number ?: 0,
            merging = isMerging,
            onDismiss = { showMergeDialog = false },
            onMerge = { vm.merge(owner, repo, prNumber, it) },
        )
    }
    if (showReviewDialog) {
        ReviewSheet(
            reviewEvent = reviewEvent,
            onReviewEventChange = { reviewEvent = it },
            sending = isSendingReview,
            onDismiss = { showReviewDialog = false },
            onSubmit = { apiValue, body -> vm.submitReview(owner, repo, prNumber, apiValue, body) },
        )
    }
    if (showMergeWarningDialog) {
        MergeWarningDialog(
            changesRequestedCount = reviews.count { it.state == "CHANGES_REQUESTED" },
            onDismiss = { showMergeWarningDialog = false },
            onMergeAnyway = { showMergeWarningDialog = false; showMergeDialog = true },
        )
    }
    editingInlineId?.let { id ->
        EditInlineCommentDialog(
            id = id,
            body = editingInlineBody,
            onBodyChange = { editingInlineBody = it },
            onDismiss = { editingInlineId = null },
            onSave = { vid, newBody -> vm.editInlineComment(vid, newBody) },
        )
    }
    pendingDeleteInlineId?.let { id ->
        DeleteInlineConfirmDialog(
            id = id,
            onDismiss = { pendingDeleteInlineId = null },
            onDelete = { vm.deleteInlineComment(it) },
        )
    }
    editingCommentId?.let { id ->
        EditCommentDialog(
            id = id,
            body = editingBody,
            onBodyChange = { editingBody = it },
            onDismiss = { editingCommentId = null },
            onSave = { vid, newBody -> vm.editComment(vid, newBody) },
        )
    }
    pendingDeleteId?.let { id ->
        DeleteCommentConfirmDialog(
            id = id,
            onDismiss = { pendingDeleteId = null },
            onDelete = { vm.deleteComment(it) },
        )
    }

}

@Composable
private fun CuratedPrToast(look: StyleLook, message: String) {
    val pal = look.palette
    Box(Modifier.fillMaxSize().navigationBarsPadding(), contentAlignment = Alignment.BottomCenter) {
        Text(
            text = message,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = pal.onInverted),
            modifier = Modifier
                .padding(bottom = 28.dp)
                .clip(RoundedCornerShape(look.shape.pill))
                .background(pal.inverted)
                .padding(horizontal = 18.dp, vertical = 10.dp),
        )
    }
}

// ── Lazy list body ───────────────────────────────────────────────────────────

private fun LazyListScope.curatedPrItems(
    look: StyleLook,
    owner: String,
    repo: String,
    prNumber: Int,
    vm: PullRequestDetailViewModel,
    pr: com.pockethub.data.remote.GitHubApi.PullRequest?,
    error: String?,
    isLoading: Boolean,
    files: List<com.pockethub.data.remote.GitHubApi.PullRequestFile>,
    filesError: String?,
    isLoadingFiles: Boolean,
    reviews: List<com.pockethub.data.remote.GitHubApi.PullRequestReview>,
    reviewsError: String?,
    isLoadingReviews: Boolean,
    comments: List<com.pockethub.data.remote.GitHubApi.IssueComment>,
    commentsError: String?,
    isLoadingComments: Boolean,
    hasMoreComments: Boolean,
    reviewCommentsError: String?,
    threadsError: String?,
    events: List<com.pockethub.data.remote.GitHubApi.IssueEvent>,
    eventsError: String?,
    isLoadingEvents: Boolean,
    eventGroups: List<List<com.pockethub.data.remote.GitHubApi.IssueEvent>>,
    commentsByPath: Map<String, List<com.pockethub.data.remote.GitHubApi.ReviewComment>>,
    diffThreads: Map<Long, ThreadState>,
    checkRuns: List<com.pockethub.data.remote.GitHubApi.CheckRun>,
    checkSummary: com.pockethub.ui.repo.CheckSummary,
    isRefreshingCheckRuns: Boolean,
    isSendingLineComment: Boolean,
    isSendingReview: Boolean,
    isSendingComment: Boolean,
    isTogglingState: Boolean,
    viewerLogin: String?,
    busyReviewComments: Set<Long>,
    readRevision: Any?,
    isGuest: Boolean,
    guestGuard: (LoginReason, () -> Unit) -> Unit,
    onBack: () -> Unit,
    onNavigateToUser: (String) -> Unit,
    onLinkClick: (String, LinkKind) -> Unit,
    dateFmt: DateFormat,
    onFilesRequested: () -> Unit,
    onReviewsRequested: () -> Unit,
    onCommentsRequested: () -> Unit,
    onEventsRequested: () -> Unit,
    onEditComment: (Long, String) -> Unit,
    onDeleteComment: (Long) -> Unit,
    onEditInline: (Long, String) -> Unit,
    onDeleteInline: (Long) -> Unit,
    onNotice: (String) -> Unit,
    onOpenMerge: () -> Unit,
    onOpenMergeWarning: () -> Unit,
    onOpenReview: (ReviewEvent) -> Unit,
    onOpenAddReviewer: () -> Unit,
    onCopyToClipboard: (String) -> Unit,
) {
    val pal = look.palette
    val margin = look.metrics.margin

    item(key = "cpr_header") {
        val view = LocalView.current
        val context = LocalContext.current
        CuratedPrHeader(
            look = look,
            owner = owner,
            repo = repo,
            prNumber = prNumber,
            pr = pr,
            onBack = { Haptics.tick(view); onBack() },
            onOpenBrowser = {
                pr?.htmlUrl?.let { url ->
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            },
        )
    }

    if (isLoading && pr == null) {
        item(key = "cpr_loading") {
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = pal.ink)
            }
        }
        return
    }
    if (pr == null && error != null) {
        item(key = "cpr_error") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.loading_failed), style = MaterialTheme.typography.titleMedium, color = pal.ink)
                Text(error, style = MaterialTheme.typography.bodySmall, color = pal.secondary)
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_retry),
                    primary = true,
                    onClick = { vm.retry(owner, repo, prNumber) },
                )
            }
        }
        return
    }
    if (pr == null) return

    // ── Summary plate: title / labels / branches / stats / state toggle ──
    item(key = "cpr_summary") {
        CuratedPrSummaryPlate(
            look = look,
            pr = pr,
            isTogglingState = isTogglingState,
            onToggleState = { vm.togglePrState(owner, repo, prNumber) },
        )
    }

    item(key = "cpr_body") {
        CuratedPrBodyTile(
            look = look,
            body = pr.body,
            repoContext = "$owner/$repo",
            onLinkClick = onLinkClick,
        )
    }

    // ── Checks / reviewers ──
    item(key = "cpr_checks") {
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            ChecksCard(
                summary = checkSummary,
                runs = checkRuns,
                isRefreshing = isRefreshingCheckRuns,
                onRefresh = { vm.refreshCheckRuns() },
            )
        }
    }
    item(key = "cpr_reviewers") {
        CuratedPrReviewersRow(
            look = look,
            pr = pr,
            reviewerWorking = false,
            onNavigateToUser = onNavigateToUser,
            onAddReviewer = { guestGuard(LoginReason.REVIEW) { onOpenAddReviewer() } },
            onRemoveReviewer = { login -> vm.removeReviewer(owner, repo, prNumber, login) },
            onGuestUnused = {},
        )
    }

    // ── Files changed ──
    item(key = "cpr_files_header") {
        LaunchedEffect(Unit) { onFilesRequested() }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.pr_files_changed, files.size),
            busy = isLoadingFiles,
        )
    }
    if (threadsError != null) {
        item(key = "cpr_threads_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = threadsError, onRetry = { vm.retryReviewComments() })
            }
        }
    }
    items(files, key = { "cpr_file-${it.filename}" }, contentType = { "diff" }) { file ->
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            FileDiffItem(
                file = file,
                commitId = pr.head?.sha,
                reviewComments = commentsByPath[file.filename].orEmpty(),
                isSendingLineComment = isSendingLineComment,
                onPostLineComment = { path, _commitId, line, body, _ ->
                    vm.postLineComment(path, line, body)
                },
                onReply = { rootId, body -> vm.replyInlineComment(rootId, body) },
                onResolve = { rootId -> vm.resolveThread(rootId) },
                onUnresolve = { rootId -> vm.unresolveThread(rootId) },
                onEditInline = { id, body -> onEditInline(id, body) },
                onDeleteInline = { id -> onDeleteInline(id) },
                threadState = diffThreads,
                currentLogin = viewerLogin,
                busyCommentIds = busyReviewComments,
            )
        }
    }
    if (filesError != null) {
        item(key = "cpr_files_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = filesError, onRetry = { vm.retryFiles() })
            }
        }
    }

    // ── Reviews ──
    item(key = "cpr_reviews_header") {
        LaunchedEffect(Unit) { onReviewsRequested() }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.pr_reviews, reviews.size),
            busy = isLoadingReviews,
        )
    }
    val changesRequestedCount = reviews.count { it.state == "CHANGES_REQUESTED" }
    if (changesRequestedCount > 0 && pr.state == "open" && !pr.merged) {
        item(key = "cpr_merge_warning") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = margin)
                    .clip(RoundedCornerShape(if (look.spec == StyleSpec.JewelSerifNight) look.shape.tile else look.shape.plate))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                    .clickable { onOpenMergeWarning() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Warning, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.pr_changes_requested_warning, changesRequestedCount),
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (pr.state == "open" && !pr.merged) {
        item(key = "cpr_review_entry") {
            val alreadyReviewedByMe = viewerLogin != null &&
                reviews.any { it.user?.login == viewerLogin && it.state in setOf("APPROVED", "CHANGES_REQUESTED", "COMMENTED") }
            Row(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                CuratedPrActionRow(
                    look = look,
                    icon = Icons.Outlined.RateReview,
                    label = if (alreadyReviewedByMe) stringResource(R.string.pr_review_already) else stringResource(R.string.pr_review_action_open),
                    busy = isSendingReview,
                    enabled = !isSendingReview,
                    primary = false,
                    onClick = {
                        guestGuard(LoginReason.REVIEW) {
                            onOpenReview(if (alreadyReviewedByMe) ReviewEvent.COMMENT else ReviewEvent.APPROVE)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (reviews.isEmpty()) {
        item(key = "cpr_reviews_empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                when {
                    isLoadingReviews -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = pal.ink)
                    reviewsError != null -> SectionError(message = reviewsError, onRetry = { vm.retryReviews() })
                    else -> Text(
                        stringResource(R.string.pr_no_reviews),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                    )
                }
            }
        }
    } else {
        items(reviews, key = { "cpr_review-${it.id}" }, contentType = { "review" }) { review ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                ReviewItem(review, onNavigateToUser = onNavigateToUser, dateFmt = dateFmt, onLinkClick = onLinkClick)
            }
        }
        reviewsError?.let { err ->
            item(key = "cpr_reviews_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                    SectionError(message = err, onRetry = { vm.retryReviews() })
                }
            }
        }
    }

    // ── Comments ──
    item(key = "cpr_comments_header") {
        LaunchedEffect(readRevision) {
            onCommentsRequested()
            if (pr.merged || false) Unit
        }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.comments_title, comments.size),
            busy = isLoadingComments,
        )
    }
    if (comments.isEmpty()) {
        item(key = "cpr_comments_empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                when {
                    commentsError != null -> SectionError(message = commentsError, onRetry = { vm.retryComments() })
                    !isLoadingComments -> Text(
                        stringResource(R.string.no_comments_yet),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                    )
                }
            }
        }
    } else {
        items(comments, key = { "cpr_comment-${it.id}" }, contentType = { "comment" }) { comment ->
            val login = viewerLogin
            val reactionFlow = remember(vm, comment.id) { vm.commentReactionState(comment.id) }
            val reactionState by reactionFlow.collectAsStateWithLifecycle(
                initialValue = emptyMap<String, Long>() to false,
            )
            LaunchedEffect(comment.id, comment.reactions?.totalCount, login, readRevision) {
                vm.loadCommentReactions(comment.id)
            }
            val state = CommentUiState(
                comment = comment,
                repoContext = "$owner/$repo",
                isMine = login != null && comment.user?.login == login,
                viewerReactions = reactionState.first,
                isReacting = reactionState.second,
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                CommentItem(
                    state = state,
                    onNavigateToUser = onNavigateToUser,
                    onLinkClick = onLinkClick,
                    onCopy = { onCopyToClipboard(state.comment.body) },
                    onEdit = { onEditComment(state.comment.id, state.comment.body) },
                    onDelete = { onDeleteComment(state.comment.id) },
                    onAddReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                    onRemoveReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                )
            }
        }
        commentsError?.let { err ->
            item(key = "cpr_comments_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                    SectionError(message = err, onRetry = { vm.retryComments() })
                }
            }
        }
    }
    if (hasMoreComments) {
        item(key = "cpr_comments_more") {
            Row(Modifier.fillMaxWidth().padding(horizontal = margin), horizontalArrangement = Arrangement.Center) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.load_more_comments),
                    primary = false,
                    enabled = !isLoadingComments,
                    onClick = { vm.loadMoreComments() },
                )
            }
        }
    }

    // ── Timeline events ──
    if (events.isNotEmpty() || eventsError != null) {
        item(key = "cpr_events_header") {
            LaunchedEffect(Unit) { onEventsRequested() }
            CuratedPrSectionHeading(
                look = look,
                label = stringResource(R.string.issue_activity),
                busy = isLoadingEvents,
            )
        }
    }
    if (events.isNotEmpty()) {
        items(eventGroups, key = { "cpr_events-${it.first().id}" }, contentType = { "events" }) { group ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                group.forEach { event -> SharedIssueEventRow(event, onNavigateToUser) }
            }
        }
    } else {
        item(key = "cpr_events_lazy") {
            LaunchedEffect(Unit) { onEventsRequested() }
        }
    }
    eventsError?.let { message ->
        item(key = "cpr_events_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = message, onRetry = { vm.retryEvents() })
            }
        }
    }

    item(key = "cpr_comment_input") {
        Column(Modifier.fillMaxWidth().padding(horizontal = margin).imePadding()) {
            CuratedPrCommentComposer(
                look = look,
                isSending = isSendingComment,
                onSend = { body -> vm.postComment(body) },
            )
        }
    }

}


// ── Masthead ─────────────────────────────────────────────────────────────────

// ── Summary plate: title / labels / branches / stats / state toggle ──
    item(key = "cpr_summary") {
        CuratedPrSummaryPlate(
            look = look,
            pr = pr,
            isTogglingState = isTogglingState,
            onToggleState = { vm.togglePrState(owner, repo, prNumber) },
        )
    }

    item(key = "cpr_body") {
        CuratedPrBodyTile(
            look = look,
            body = pr.body,
            repoContext = "$owner/$repo",
            onLinkClick = onLinkClick,
        )
    }

    // ── Checks / reviewers ──
    item(key = "cpr_checks") {
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            ChecksCard(
                summary = checkSummary,
                runs = checkRuns,
                isRefreshing = isRefreshingCheckRuns,
                onRefresh = { vm.refreshCheckRuns() },
            )
        }
    }
    item(key = "cpr_reviewers") {
        CuratedPrReviewersRow(
            look = look,
            pr = pr,
            reviewerWorking = false,
            onNavigateToUser = onNavigateToUser,
            onAddReviewer = { guestGuard(LoginReason.REVIEW) { onOpenAddReviewer() } },
            onRemoveReviewer = { login -> vm.removeReviewer(owner, repo, prNumber, login) },
            onGuestUnused = {},
        )
    }

    // ── Files changed ──
    item(key = "cpr_files_header") {
        LaunchedEffect(Unit) { onFilesRequested() }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.pr_files_changed, files.size),
            busy = isLoadingFiles,
        )
    }
    if (threadsError != null) {
        item(key = "cpr_threads_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = threadsError, onRetry = { vm.retryReviewComments() })
            }
        }
    }
    items(files, key = { "cpr_file-${it.filename}" }, contentType = { "diff" }) { file ->
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            FileDiffItem(
                file = file,
                commitId = pr.head?.sha,
                reviewComments = commentsByPath[file.filename].orEmpty(),
                isSendingLineComment = isSendingLineComment,
                onPostLineComment = { path, _commitId, line, body, _ ->
                    vm.postLineComment(path, line, body)
                },
                onReply = { rootId, body -> vm.replyInlineComment(rootId, body) },
                onResolve = { rootId -> vm.resolveThread(rootId) },
                onUnresolve = { rootId -> vm.unresolveThread(rootId) },
                onEditInline = { id, body -> onEditInline(id, body) },
                onDeleteInline = { id -> onDeleteInline(id) },
                threadState = diffThreads,
                currentLogin = viewerLogin,
                busyCommentIds = busyReviewComments,
            )
        }
    }
    if (filesError != null) {
        item(key = "cpr_files_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = filesError, onRetry = { vm.retryFiles() })
            }
        }
    }

    // ── Reviews ──
    item(key = "cpr_reviews_header") {
        LaunchedEffect(Unit) { onReviewsRequested() }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.pr_reviews, reviews.size),
            busy = isLoadingReviews,
        )
    }
    val changesRequestedCount = reviews.count { it.state == "CHANGES_REQUESTED" }
    if (changesRequestedCount > 0 && pr.state == "open" && !pr.merged) {
        item(key = "cpr_merge_warning") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = margin)
                    .clip(RoundedCornerShape(if (look.spec == StyleSpec.JewelSerifNight) look.shape.tile else look.shape.plate))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                    .clickable { onOpenMergeWarning() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Warning, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.pr_changes_requested_warning, changesRequestedCount),
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (pr.state == "open" && !pr.merged) {
        item(key = "cpr_review_entry") {
            val alreadyReviewedByMe = viewerLogin != null &&
                reviews.any { it.user?.login == viewerLogin && it.state in setOf("APPROVED", "CHANGES_REQUESTED", "COMMENTED") }
            Row(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                CuratedPrActionRow(
                    look = look,
                    icon = Icons.Outlined.RateReview,
                    label = if (alreadyReviewedByMe) stringResource(R.string.pr_review_already) else stringResource(R.string.pr_review_action_open),
                    busy = isSendingReview,
                    enabled = !isSendingReview,
                    primary = false,
                    onClick = {
                        guestGuard(LoginReason.REVIEW) {
                            onOpenReview(if (alreadyReviewedByMe) ReviewEvent.COMMENT else ReviewEvent.APPROVE)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (reviews.isEmpty()) {
        item(key = "cpr_reviews_empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                when {
                    isLoadingReviews -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = pal.ink)
                    reviewsError != null -> SectionError(message = reviewsError, onRetry = { vm.retryReviews() })
                    else -> Text(
                        stringResource(R.string.pr_no_reviews),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                    )
                }
            }
        }
    } else {
        items(reviews, key = { "cpr_review-${it.id}" }, contentType = { "review" }) { review ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                ReviewItem(review, onNavigateToUser = onNavigateToUser, dateFmt = dateFmt, onLinkClick = onLinkClick)
            }
        }
        reviewsError?.let { err ->
            item(key = "cpr_reviews_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                    SectionError(message = err, onRetry = { vm.retryReviews() })
                }
            }
        }
    }

    // ── Comments ──
    item(key = "cpr_comments_header") {
        LaunchedEffect(readRevision) {
            onCommentsRequested()
            if (pr.merged || false) Unit
        }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.comments_title, comments.size),
            busy = isLoadingComments,
        )
    }
    if (comments.isEmpty()) {
        item(key = "cpr_comments_empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                when {
                    commentsError != null -> SectionError(message = commentsError, onRetry = { vm.retryComments() })
                    !isLoadingComments -> Text(
                        stringResource(R.string.no_comments_yet),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                    )
                }
            }
        }
    } else {
        items(comments, key = { "cpr_comment-${it.id}" }, contentType = { "comment" }) { comment ->
            val login = viewerLogin
            val reactionFlow = remember(vm, comment.id) { vm.commentReactionState(comment.id) }
            val reactionState by reactionFlow.collectAsStateWithLifecycle(
                initialValue = emptyMap<String, Long>() to false,
            )
            LaunchedEffect(comment.id, comment.reactions?.totalCount, login, readRevision) {
                vm.loadCommentReactions(comment.id)
            }
            val state = CommentUiState(
                comment = comment,
                repoContext = "$owner/$repo",
                isMine = login != null && comment.user?.login == login,
                viewerReactions = reactionState.first,
                isReacting = reactionState.second,
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                CommentItem(
                    state = state,
                    onNavigateToUser = onNavigateToUser,
                    onLinkClick = onLinkClick,
                    onCopy = { onCopyToClipboard(state.comment.body) },
                    onEdit = { onEditComment(state.comment.id, state.comment.body) },
                    onDelete = { onDeleteComment(state.comment.id) },
                    onAddReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                    onRemoveReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                )
            }
        }
        commentsError?.let { err ->
            item(key = "cpr_comments_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                    SectionError(message = err, onRetry = { vm.retryComments() })
                }
            }
        }
    }
    if (hasMoreComments) {
        item(key = "cpr_comments_more") {
            Row(Modifier.fillMaxWidth().padding(horizontal = margin), horizontalArrangement = Arrangement.Center) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.load_more_comments),
                    primary = false,
                    enabled = !isLoadingComments,
                    onClick = { vm.loadMoreComments() },
                )
            }
        }
    }

    // ── Timeline events ──
    if (events.isNotEmpty() || eventsError != null) {
        item(key = "cpr_events_header") {
            LaunchedEffect(Unit) { onEventsRequested() }
            CuratedPrSectionHeading(
                look = look,
                label = stringResource(R.string.issue_activity),
                busy = isLoadingEvents,
            )
        }
    }
    if (events.isNotEmpty()) {
        items(eventGroups, key = { "cpr_events-${it.first().id}" }, contentType = { "events" }) { group ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                group.forEach { event -> SharedIssueEventRow(event, onNavigateToUser) }
            }
        }
    } else {
        item(key = "cpr_events_lazy") {
            LaunchedEffect(Unit) { onEventsRequested() }
        }
    }
    eventsError?.let { message ->
        item(key = "cpr_events_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = message, onRetry = { vm.retryEvents() })
            }
        }
    }

    item(key = "cpr_comment_input") {
        Column(Modifier.fillMaxWidth().padding(horizontal = margin).imePadding()) {
            CuratedPrCommentComposer(
                look = look,
                isSending = isSendingComment,
                onSend = { body -> vm.postComment(body) },
            )
        }
    }

}


// ── Masthead ─────────────────────────────────────────────────────────────────

@Composable
private fun CuratedPrHeader(
    look: StyleLook,
    owner: String,
    repo: String,
    prNumber: Int,
    pr: com.pockethub.data.remote.GitHubApi.PullRequest?,
    onBack: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier
            .fillMaxWidth()
            .background(pal.canvas)
            .statusBarsPadding()
            .padding(horizontal = look.metrics.margin)
            .padding(top = 6.dp, bottom = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CuratedPrCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(10.dp))
            Eyebrow("$owner/$repo · #$prNumber", pal.secondary, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            CuratedPrCircleButton(look, Icons.AutoMirrored.Outlined.OpenInNew, "Open in browser", onOpenBrowser)
        }
        Spacer(Modifier.height(if (jewel) 14.dp else 10.dp))
        if (jewel) {
            JewelHeadline(lead = "Pull request ", payload = "#$prNumber", payloadColor = pal.accent, color = pal.ink)
        } else {
            InkDisplay("Pull request", color = pal.ink)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CuratedPrStatePill(look, state = pr?.state, merged = pr?.merged == true)
            Spacer(Modifier.width(10.dp))
            Text(
                text = pr?.title ?: "PR #$prNumber",
                style = TextStyle(
                    fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    color = pal.ink,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

// ── Summary plate: title / labels / branches / stats / state toggle ──
    item(key = "cpr_summary") {
        CuratedPrSummaryPlate(
            look = look,
            pr = pr,
            isTogglingState = isTogglingState,
            onToggleState = { vm.togglePrState(owner, repo, prNumber) },
        )
    }

    item(key = "cpr_body") {
        CuratedPrBodyTile(
            look = look,
            body = pr.body,
            repoContext = "$owner/$repo",
            onLinkClick = onLinkClick,
        )
    }

    // ── Checks / reviewers ──
    item(key = "cpr_checks") {
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            ChecksCard(
                summary = checkSummary,
                runs = checkRuns,
                isRefreshing = isRefreshingCheckRuns,
                onRefresh = { vm.refreshCheckRuns() },
            )
        }
    }
    item(key = "cpr_reviewers") {
        CuratedPrReviewersRow(
            look = look,
            pr = pr,
            reviewerWorking = false,
            onNavigateToUser = onNavigateToUser,
            onAddReviewer = { guestGuard(LoginReason.REVIEW) { onOpenAddReviewer() } },
            onRemoveReviewer = { login -> vm.removeReviewer(owner, repo, prNumber, login) },
            onGuestUnused = {},
        )
    }

    // ── Files changed ──
    item(key = "cpr_files_header") {
        LaunchedEffect(Unit) { onFilesRequested() }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.pr_files_changed, files.size),
            busy = isLoadingFiles,
        )
    }
    if (threadsError != null) {
        item(key = "cpr_threads_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = threadsError, onRetry = { vm.retryReviewComments() })
            }
        }
    }
    items(files, key = { "cpr_file-${it.filename}" }, contentType = { "diff" }) { file ->
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            FileDiffItem(
                file = file,
                commitId = pr.head?.sha,
                reviewComments = commentsByPath[file.filename].orEmpty(),
                isSendingLineComment = isSendingLineComment,
                onPostLineComment = { path, _commitId, line, body, _ ->
                    vm.postLineComment(path, line, body)
                },
                onReply = { rootId, body -> vm.replyInlineComment(rootId, body) },
                onResolve = { rootId -> vm.resolveThread(rootId) },
                onUnresolve = { rootId -> vm.unresolveThread(rootId) },
                onEditInline = { id, body -> onEditInline(id, body) },
                onDeleteInline = { id -> onDeleteInline(id) },
                threadState = diffThreads,
                currentLogin = viewerLogin,
                busyCommentIds = busyReviewComments,
            )
        }
    }
    if (filesError != null) {
        item(key = "cpr_files_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = filesError, onRetry = { vm.retryFiles() })
            }
        }
    }

    // ── Reviews ──
    item(key = "cpr_reviews_header") {
        LaunchedEffect(Unit) { onReviewsRequested() }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.pr_reviews, reviews.size),
            busy = isLoadingReviews,
        )
    }
    val changesRequestedCount = reviews.count { it.state == "CHANGES_REQUESTED" }
    if (changesRequestedCount > 0 && pr.state == "open" && !pr.merged) {
        item(key = "cpr_merge_warning") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = margin)
                    .clip(RoundedCornerShape(if (look.spec == StyleSpec.JewelSerifNight) look.shape.tile else look.shape.plate))
                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                    .clickable { onOpenMergeWarning() }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Warning, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.pr_changes_requested_warning, changesRequestedCount),
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.error),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (pr.state == "open" && !pr.merged) {
        item(key = "cpr_review_entry") {
            val alreadyReviewedByMe = viewerLogin != null &&
                reviews.any { it.user?.login == viewerLogin && it.state in setOf("APPROVED", "CHANGES_REQUESTED", "COMMENTED") }
            Row(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                CuratedPrActionRow(
                    look = look,
                    icon = Icons.Outlined.RateReview,
                    label = if (alreadyReviewedByMe) stringResource(R.string.pr_review_already) else stringResource(R.string.pr_review_action_open),
                    busy = isSendingReview,
                    enabled = !isSendingReview,
                    primary = false,
                    onClick = {
                        guestGuard(LoginReason.REVIEW) {
                            onOpenReview(if (alreadyReviewedByMe) ReviewEvent.COMMENT else ReviewEvent.APPROVE)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (reviews.isEmpty()) {
        item(key = "cpr_reviews_empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                when {
                    isLoadingReviews -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = pal.ink)
                    reviewsError != null -> SectionError(message = reviewsError, onRetry = { vm.retryReviews() })
                    else -> Text(
                        stringResource(R.string.pr_no_reviews),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                    )
                }
            }
        }
    } else {
        items(reviews, key = { "cpr_review-${it.id}" }, contentType = { "review" }) { review ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                ReviewItem(review, onNavigateToUser = onNavigateToUser, dateFmt = dateFmt, onLinkClick = onLinkClick)
            }
        }
        reviewsError?.let { err ->
            item(key = "cpr_reviews_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                    SectionError(message = err, onRetry = { vm.retryReviews() })
                }
            }
        }
    }

    // ── Comments ──
    item(key = "cpr_comments_header") {
        LaunchedEffect(readRevision) {
            onCommentsRequested()
            if (pr.merged || false) Unit
        }
        CuratedPrSectionHeading(
            look = look,
            label = stringResource(R.string.comments_title, comments.size),
            busy = isLoadingComments,
        )
    }
    if (comments.isEmpty()) {
        item(key = "cpr_comments_empty") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                when {
                    commentsError != null -> SectionError(message = commentsError, onRetry = { vm.retryComments() })
                    !isLoadingComments -> Text(
                        stringResource(R.string.no_comments_yet),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                    )
                }
            }
        }
    } else {
        items(comments, key = { "cpr_comment-${it.id}" }, contentType = { "comment" }) { comment ->
            val login = viewerLogin
            val reactionFlow = remember(vm, comment.id) { vm.commentReactionState(comment.id) }
            val reactionState by reactionFlow.collectAsStateWithLifecycle(
                initialValue = emptyMap<String, Long>() to false,
            )
            LaunchedEffect(comment.id, comment.reactions?.totalCount, login, readRevision) {
                vm.loadCommentReactions(comment.id)
            }
            val state = CommentUiState(
                comment = comment,
                repoContext = "$owner/$repo",
                isMine = login != null && comment.user?.login == login,
                viewerReactions = reactionState.first,
                isReacting = reactionState.second,
            )
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                CommentItem(
                    state = state,
                    onNavigateToUser = onNavigateToUser,
                    onLinkClick = onLinkClick,
                    onCopy = { onCopyToClipboard(state.comment.body) },
                    onEdit = { onEditComment(state.comment.id, state.comment.body) },
                    onDelete = { onDeleteComment(state.comment.id) },
                    onAddReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                    onRemoveReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                )
            }
        }
        commentsError?.let { err ->
            item(key = "cpr_comments_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                    SectionError(message = err, onRetry = { vm.retryComments() })
                }
            }
        }
    }
    if (hasMoreComments) {
        item(key = "cpr_comments_more") {
            Row(Modifier.fillMaxWidth().padding(horizontal = margin), horizontalArrangement = Arrangement.Center) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.load_more_comments),
                    primary = false,
                    enabled = !isLoadingComments,
                    onClick = { vm.loadMoreComments() },
                )
            }
        }
    }

    // ── Timeline events ──
    if (events.isNotEmpty() || eventsError != null) {
        item(key = "cpr_events_header") {
            LaunchedEffect(Unit) { onEventsRequested() }
            CuratedPrSectionHeading(
                look = look,
                label = stringResource(R.string.issue_activity),
                busy = isLoadingEvents,
            )
        }
    }
    if (events.isNotEmpty()) {
        items(eventGroups, key = { "cpr_events-${it.first().id}" }, contentType = { "events" }) { group ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                group.forEach { event -> SharedIssueEventRow(event, onNavigateToUser) }
            }
        }
    } else {
        item(key = "cpr_events_lazy") {
            LaunchedEffect(Unit) { onEventsRequested() }
        }
    }
    eventsError?.let { message ->
        item(key = "cpr_events_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                SectionError(message = message, onRetry = { vm.retryEvents() })
            }
        }
    }

    item(key = "cpr_comment_input") {
        Column(Modifier.fillMaxWidth().padding(horizontal = margin).imePadding()) {
            CuratedPrCommentComposer(
                look = look,
                isSending = isSendingComment,
                onSend = { body -> vm.postComment(body) },
            )
        }
    }

}


// ── Masthead ─────────────────────────────────────────────────────────────────

@Composable
private fun CuratedPrSummaryPlate(
    look: StyleLook,
    pr: com.pockethub.data.remote.GitHubApi.PullRequest,
    isTogglingState: Boolean,
    onToggleState: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    val sem = semanticColors()
    Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(pal.plate)
                .padding(look.metrics.platePadding),
        ) {
            if (pr.labels.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pr.labels.take(5).forEach { label ->
                        val bg = runCatching { Color(("FF" + (label.color ?: "888888")).toLong(16)) }.getOrDefault(pal.well)
                        val textColor = rememberContrastColor(bg)
                        Text(
                            label.name,
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = textColor),
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(bg)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (pr.head != null && pr.base != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonoLabel(pr.head.ref, pal.ink, size = 11, weight = FontWeight.SemiBold, maxLines = 1)
                    Spacer(Modifier.width(6.dp))
                    Text("→", style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, color = pal.tertiary))
                    Spacer(Modifier.width(6.dp))
                    MonoLabel(pr.base.ref, pal.secondary, size = 11, maxLines = 1)
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.pr_files_summary, pr.changedFiles, pr.additions, pr.deletions),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary),
                )
                Spacer(Modifier.width(8.dp))
                Text("+${pr.additions}", style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = sem.success))
                Spacer(Modifier.width(4.dp))
                Text("-${pr.deletions}", style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = sem.danger))
            }
            if (!pr.merged) {
                Spacer(Modifier.height(14.dp))
                Hairline(color = pal.rule)
                Spacer(Modifier.height(12.dp))
                val isOpen = pr.state == "open"
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CuratedPrActionRow(
                        look = look,
                        icon = if (isOpen) Icons.Outlined.Close else Icons.Outlined.Refresh,
                        label = stringResource(if (isOpen) R.string.pr_close_action else R.string.pr_reopen_action),
                        busy = isTogglingState,
                        enabled = !isTogglingState,
                        primary = true,
                        onClick = onToggleState,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (jewel) {
            val blob = look.blobs[(pr.number) % look.blobs.size]
            CornerBlob(blob, size = 40.dp, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun CuratedPrActionRow(
    look: StyleLook,
    icon: ImageVector,
    label: String,
    busy: Boolean,
    enabled: Boolean,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = if (primary) pal.inverted else if (primary) pal.well else Color.Transparent
    val fg = if (primary) pal.onInverted else pal.ink
    Row(
        modifier
            .clip(shape)
            .background(if (enabled) bg else pal.well)
            .then(if (!primary) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = fg)
        } else {
            Icon(icon, null, Modifier.size(15.dp), tint = if (enabled) fg else pal.tertiary)
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (enabled) fg else pal.tertiary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CuratedPrBodyTile(
    look: StyleLook,
    body: String?,
    repoContext: String,
    onLinkClick: (String, LinkKind) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin)
            .clip(shape)
            .background(pal.plate)
            .padding(look.metrics.platePadding),
    ) {
        if (jewel) {
            Eyebrow("description", pal.tertiary)
            Spacer(Modifier.height(6.dp))
        }
        if (body.isNullOrBlank()) {
            Text(
                stringResource(R.string.no_description),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
            )
        } else {
            MarkdownText(
                markdown = body,
                modifier = Modifier.fillMaxWidth(),
                repoContext = repoContext,
                onLinkClick = onLinkClick,
            )
        }
    }
}

@Composable
private fun CuratedPrReviewersRow(
    look: StyleLook,
    pr: com.pockethub.data.remote.GitHubApi.PullRequest,
    reviewerWorking: Boolean,
    onNavigateToUser: (String) -> Unit,
    onAddReviewer: () -> Unit,
    onRemoveReviewer: (String) -> Unit,
    onGuestUnused: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin)
            .clip(shape)
            .background(pal.well)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.pr_reviewers), pal.secondary)
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .clip(RoundedCornerShape(look.shape.pill))
                    .border(1.dp, pal.rule, RoundedCornerShape(look.shape.pill))
                    .clickable(enabled = !reviewerWorking, onClick = onAddReviewer)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.PersonAdd, null, Modifier.size(14.dp), tint = pal.ink)
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.pr_add_reviewer),
                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = pal.ink),
                )
            }
        }
        if (pr.requestedReviewers.isEmpty()) {
            Text(
                stringResource(R.string.pr_no_reviewers),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pr.requestedReviewers.forEach { reviewer ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(look.shape.pill))
                            .background(pal.plate)
                            .clickable { onNavigateToUser(reviewer.login) }
                            .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PhAsyncImage(
                            model = reviewer.avatarUrl,
                            contentDescription = reviewer.login,
                            modifier = Modifier.size(18.dp).clip(CircleShape),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "@${reviewer.login}",
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = pal.ink),
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.action_remove),
                            tint = pal.tertiary,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable(enabled = !reviewerWorking) { onRemoveReviewer(reviewer.login) },
                        )
                    }
                }
            }
        }
    }
    onGuestUnused
}

@Composable
private fun CuratedPrSectionHeading(
    look: StyleLook,
    label: String,
    busy: Boolean = false,
) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).padding(top = 6.dp)) {
        Hairline(color = pal.rule)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(label, pal.secondary)
            if (busy) {
                Spacer(Modifier.width(8.dp))
                CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = pal.ink)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CuratedPrCommentComposer(
    look: StyleLook,
    isSending: Boolean,
    onSend: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth()) {
        if (jewel) {
            Eyebrow("comment", pal.tertiary)
            Spacer(Modifier.height(6.dp))
        }
        val fieldShape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
        BasicTextField(
            value = text,
            onValueChange = { text = it },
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
                    if (text.isEmpty()) {
                        Text(
                            stringResource(R.string.comment_placeholder),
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
                label = stringResource(R.string.action_comment),
                primary = true,
                enabled = !isSending && text.isNotBlank(),
                onClick = {
                    if (text.isNotBlank()) {
                        onSend(text.trim())
                        text = ""
                    }
                },
            )
        }
    }
}
