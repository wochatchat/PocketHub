package com.pockethub.ui.curated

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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Refresh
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
import com.pockethub.data.model.Issue
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.CommentItem
import com.pockethub.ui.components.CommentUiState
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.IssueEventRow as SharedIssueEventRow
import com.pockethub.ui.components.LoginReason
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.components.rememberGuestGuard
import com.pockethub.ui.components.rememberRestorableListState
import com.pockethub.ui.curated.CuratedSheet
import com.pockethub.ui.curated.CuratedSheetButton
import com.pockethub.ui.curated.CuratedSheetTitle
import com.pockethub.ui.markdown.GitHubLinkNav
import com.pockethub.ui.markdown.MarkdownText
import com.pockethub.ui.markdown.rememberGitHubLinkHandler
import com.pockethub.ui.repo.AttachmentBar
import com.pockethub.ui.components.rememberContrastColor
import com.pockethub.ui.repo.IssueDetailViewModel
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import kotlinx.coroutines.launch
import com.pockethub.ui.theme.blobAt

private val IssueInkBlue = Color(0xFF2563EB)

/**
 * Curated issue detail (redesign v2) — same [IssueDetailViewModel], same
 * comments / events / edit / lock semantics; only the chrome is restyled.
 *
 * Ink & Stone: notebook masthead with the issue number over the slate
 * underline, a white plate for the issue body (labels, meta, close/reopen),
 * hairline-separated comment plates and a bare activity timeline.
 * Jewel Serif Night: serif headline ("Issue *#42*"), jewel tile masthead with
 * a corner blob, comment tiles whose hue rotates, activity timeline on black.
 */
@Composable
fun CuratedIssueDetailScreen(
    owner: String,
    repo: String,
    issueNumber: Int,
    look: StyleLook,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToUser: (String) -> Unit,
    onNavigateToFile: (String, String, String, String?) -> Unit,
    onNavigateToRepoTab: (String, String, String?) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onNavigateToCommit: (String, String, String) -> Unit,
    onBack: () -> Unit,
    vm: IssueDetailViewModel,
    downloadVm: com.pockethub.ui.download.DownloadViewModel,
) {
    val pal = look.palette
    val view = LocalView.current
    val context = LocalContext.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val margin = look.metrics.margin

    val issue by vm.issue.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val isSendingComment by vm.isSendingComment.collectAsStateWithLifecycle()
    val isTogglingState by vm.isTogglingState.collectAsStateWithLifecycle()
    val isSaving by vm.isSaving.collectAsStateWithLifecycle()
    val isLocking by vm.isLocking.collectAsStateWithLifecycle()
    val hasMoreComments by vm.hasMoreComments.collectAsStateWithLifecycle()
    val isLoadingComments by vm.isLoadingComments.collectAsStateWithLifecycle()
    val isLoadingMoreComments by vm.isLoadingMoreComments.collectAsStateWithLifecycle()
    val commentsError by vm.commentsError.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val eventsError by vm.eventsError.collectAsStateWithLifecycle()
    val guestGuard = rememberGuestGuard()
    val scope = rememberCoroutineScope()
    // State-derived flags must be read outside the LazyColumn scope: reading
    // a StateFlow value inside a LazyListScope lambda is not composable.
    val showLoading = isLoading && issue == null
    val showError = issue == null && error != null
    val currentLogin by vm.currentLogin.collectAsStateWithLifecycle()
    val viewerReactions by vm.viewerReactions.collectAsStateWithLifecycle()
    val busyComments by vm.busyComments.collectAsStateWithLifecycle()
    val commentAttachments by vm.commentAttachments.collectAsStateWithLifecycle()
    val isGuest = LocalGuestMode.current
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

    var showEditDialog by remember { mutableStateOf(false) }
    var editingCommentId by remember { mutableStateOf<Long?>(null) }
    var editingBody by remember { mutableStateOf("") }
    var pendingDeleteId by remember { mutableStateOf<Long?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            notice = msg
            vm.clearActionMessage()
        }
    }
    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(2600)
            notice = null
        }
    }
    LaunchedEffect(owner, repo, issueNumber) {
        vm.loadIssue(owner, repo, issueNumber)
    }
    LaunchedEffect(showEditDialog, owner, repo) {
        if (showEditDialog) vm.loadMetadata(owner, repo)
    }

    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        LazyColumn(
            state = rememberRestorableListState(contentReady = issue != null),
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            curatedIssueItems(
                look = look, owner = owner, repo = repo, issueNumber = issueNumber,
                vm = vm, issue = issue, error = error, comments = comments,
                isSendingComment = isSendingComment, isTogglingState = isTogglingState,
                isLoadingComments = isLoadingComments, isLoadingMoreComments = isLoadingMoreComments,
                hasMoreComments = hasMoreComments, commentsError = commentsError,
                events = events, eventsError = eventsError, showLoading = showLoading, showError = showError,
                guestGuard = guestGuard, onBack = onBack, onNavigateToUser = onNavigateToUser,
                onLinkClick = onLinkClick, onToggleEdit = { showEditDialog = true },
                onEditComment = { id, b -> editingCommentId = id; editingBody = b },
                onDeleteComment = { id -> pendingDeleteId = id }, onNotice = { notice = it },
                isSaving = isSaving,
                isLocking = isLocking,
                currentLogin = currentLogin,
                viewerReactions = viewerReactions,
                busyComments = busyComments,
                commentAttachments = commentAttachments,
                isGuest = isGuest,
            )
        }

        // Transient action result (close/reopen/save/lock) — one-line toast pill.
        notice?.let { message ->
            CuratedIssueToast(look = look, message = message)
        }
    }

    if (showEditDialog && issue != null) {
        CuratedIssueEditSheet(
            look = look,
            issue = issue!!,
            availableLabels = vm.repositoryLabels.collectAsStateWithLifecycle().value,
            milestones = vm.milestones.collectAsStateWithLifecycle().value,
            assignableUsers = vm.assignableUsers.collectAsStateWithLifecycle().value,
            isSaving = isSaving,
            onDismiss = { showEditDialog = false },
            onSave = { title, body, labels, assignees, milestone ->
                showEditDialog = false
                vm.saveIssue(title, body, labels, assignees, milestone)
            },
        )
    }
    editingCommentId?.let { id ->
        CuratedCommentEditSheet(
            look = look,
            initialBody = editingBody,
            onDismiss = { editingCommentId = null },
            onSave = { newBody ->
                vm.editComment(id, newBody)
                editingCommentId = null
            },
        )
    }
    pendingDeleteId?.let { id ->
        CuratedSheet(look = look, onDismiss = { pendingDeleteId = null }) {
            CuratedSheetTitle(look, stringResource(R.string.comment_delete_confirm_title))
            Text(
                stringResource(R.string.comment_delete_confirm_message),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_cancel),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { pendingDeleteId = null },
                )
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_delete),
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        vm.deleteComment(id)
                        pendingDeleteId = null
                    },
                )
            }
        }
    }
}

// ── Masthead ─────────────────────────────────────────────────────────────────

@Composable
private fun CuratedIssueHeader(
    look: StyleLook,
    owner: String,
    repo: String,
    number: Int,
    issue: Issue?,
    isLocking: Boolean,
    isSaving: Boolean,
    isTogglingState: Boolean,
    onBack: () -> Unit,
    onLock: () -> Unit,
    onEdit: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = look.metrics.margin)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CuratedIssueCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack)
            Spacer(Modifier.weight(1f))
            Eyebrow("$owner/$repo", pal.secondary)
            Spacer(Modifier.width(10.dp))
            CuratedIssueCircleButton(
                look,
                if (issue?.locked == true) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                stringResource(if (issue?.locked == true) R.string.issue_unlock_action else R.string.issue_lock_action),
                onLock,
                enabled = issue != null && !isLocking && !isSaving && !isTogglingState,
                busy = isLocking,
            )
            Spacer(Modifier.width(8.dp))
            CuratedIssueCircleButton(
                look,
                Icons.Outlined.Edit,
                stringResource(R.string.action_edit_issue),
                onEdit,
                enabled = issue != null && !isSaving,
            )
            Spacer(Modifier.width(8.dp))
            CuratedIssueCircleButton(
                look,
                Icons.AutoMirrored.Outlined.OpenInNew,
                stringResource(R.string.cd_open_in_browser),
                onOpenBrowser,
            )
        }
        Spacer(Modifier.height(if (jewel) 18.dp else 14.dp))
        if (jewel) {
            JewelHeadline(
                lead = stringResource(R.string.curated_issue_lead),
                payload = "#$number",
                payloadColor = pal.jewels[1],
                color = pal.ink,
                size = 30,
                maxLines = 1,
                modifier = Modifier.sharedElementFor(
                    CuratedSharedKeys.issue(owner, repo, number), 6.dp,
                ),
            )
        } else {
            InkDisplay(
                "#$number", pal.ink, size = 34, maxLines = 1,
                modifier = Modifier.sharedElementFor(
                    CuratedSharedKeys.issue(owner, repo, number), 6.dp,
                ),
            )
            Spacer(Modifier.height(8.dp))
            Box(Modifier.width(64.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(IssueInkBlue))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CuratedIssueStateBadge(look, state = issue?.state ?: "open")
            issue?.user?.let { user ->
                Spacer(Modifier.width(8.dp))
                PhAsyncImage(
                    model = user.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(5.dp))
                MonoLabel(user.login, pal.secondary, size = 11)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** Ink: solid black open / outlined closed dot tag. Jewel: jewel-hued tone. */
@Composable
private fun CuratedIssueStateBadge(look: StyleLook, state: String) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val open = state == "open"
    val bg: Color
    val fg: Color
    if (jewel) {
        bg = if (open) pal.jewels[0] else pal.jewels[3]
        fg = Color(0xFF0B0B0B)
    } else {
        bg = if (open) pal.inverted else Color.Transparent
        fg = if (open) pal.onInverted else pal.secondary
    }
    val shape = RoundedCornerShape(look.shape.pill)
    Text(
        text = stringResource(if (open) R.string.issue_state_open else R.string.issue_state_closed).uppercase(),
        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, letterSpacing = 0.8.sp, color = fg),
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .then(if (!jewel && !open) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun CuratedIssueCircleButton(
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

// ── Body + actions ───────────────────────────────────────────────────────────

@Composable
private fun CuratedIssueBodyTile(
    look: StyleLook,
    issue: Issue,
    repoContext: String,
    onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(pal.plate)
                .padding(look.metrics.platePadding),
        ) {
            if (jewel) {
                Eyebrow("issue", pal.tertiary)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = issue.title,
                style = TextStyle(
                    fontFamily = if (jewel) com.pockethub.ui.theme.PlayfairFamily else LexendFamily,
                    fontWeight = if (jewel) FontWeight.SemiBold else FontWeight.Bold,
                    fontSize = if (jewel) 21.sp else 18.sp,
                    lineHeight = if (jewel) 27.sp else 25.sp,
                    color = pal.ink,
                ),
            )
            if (issue.labels.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                CuratedIssueLabels(look, issue.labels)
            }
            if (issue.milestone != null || issue.assignees.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    issue.milestone?.let { milestone ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Label, null, Modifier.size(14.dp), tint = pal.secondary)
                            Spacer(Modifier.width(4.dp))
                            MonoLabel(milestone.title, pal.secondary, size = 11)
                        }
                    }
                    issue.assignees.take(4).forEach { assignee ->
                        PhAsyncImage(
                            model = assignee.avatarUrl,
                            contentDescription = assignee.login,
                            modifier = Modifier.size(20.dp).clip(CircleShape),
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Hairline(color = pal.rule)
            Spacer(Modifier.height(14.dp))
            if (issue.body.isNullOrBlank()) {
                Text(
                    stringResource(R.string.no_description),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
                )
            } else {
                MarkdownText(
                    markdown = issue.body.orEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    repoContext = repoContext,
                    onLinkClick = onLinkClick,
                )
            }
        }
        if (jewel) {
            val blob = look.blobAt((issue.number))
            CornerBlob(blob, size = 40.dp, modifier = Modifier.align(Alignment.TopEnd).padding(top = 0.dp))
        }
    }
}

@Composable
private fun CuratedIssueLabels(look: StyleLook, labels: List<Issue.Label>) {
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val pal = look.palette
    // Same contrast rule as legacy: pick black/white text against the label
    // colour GitHub supplies.
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.take(6).chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { label ->
                    val bg = remember { runCatching { Color(("FF" + (label.color ?: "888888")).toLong(16)) }.getOrDefault(pal.well) }
                    val fg = rememberContrastColor(bg)
                    Text(
                        label.name,
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, color = fg),
                        modifier = Modifier
                            .clip(RoundedCornerShape(if (jewel) 999.dp else 4.dp))
                            .background(bg)
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CuratedIssueStateActions(
    look: StyleLook,
    issue: Issue,
    isTogglingState: Boolean,
    isLocking: Boolean,
    onToggleState: () -> Unit,
    onToggleLock: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val open = issue.state == "open"
    Row(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CuratedIssuePrimaryAction(
            look = look,
            icon = if (open) Icons.Outlined.CheckCircle else Icons.Outlined.Refresh,
            label = stringResource(if (open) R.string.action_close_issue else R.string.action_reopen_issue),
            busy = isTogglingState,
            enabled = !isTogglingState && !isLocking,
            onClick = onToggleState,
            modifier = Modifier.weight(1f),
        )
        CuratedIssueGhostAction(
            look = look,
            icon = if (issue.locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
            label = stringResource(if (issue.locked) R.string.issue_unlock_action else R.string.issue_lock_action),
            busy = isLocking,
            enabled = !isTogglingState && !isLocking,
            onClick = onToggleLock,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun CuratedIssuePrimaryAction(
    look: StyleLook,
    icon: ImageVector,
    label: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    Row(
        modifier
            .clip(shape)
            .background(if (enabled) pal.inverted else pal.well)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = pal.onInverted)
        } else {
            Icon(icon, null, Modifier.size(15.dp), tint = if (enabled) pal.onInverted else pal.tertiary)
            Spacer(Modifier.width(6.dp))
            Text(label, style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (enabled) pal.onInverted else pal.tertiary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CuratedIssueGhostAction(
    look: StyleLook,
    icon: ImageVector,
    label: String,
    busy: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    val shape = RoundedCornerShape(look.shape.pill)
    Row(
        modifier
            .clip(shape)
            .border(1.dp, pal.rule, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = pal.ink)
        } else {
            Icon(icon, null, Modifier.size(15.dp), tint = if (enabled) pal.ink else pal.tertiary)
            Spacer(Modifier.width(6.dp))
            Text(label, style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = if (enabled) pal.ink else pal.tertiary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CuratedIssueCommentsHeading(
    look: StyleLook,
    count: Int,
    isLoading: Boolean,
    isEmpty: Boolean,
    error: String?,
    modifier: Modifier = Modifier,
) {
    val pal = look.palette
    Column(modifier.fillMaxWidth()) {
        Hairline(color = pal.rule)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(R.string.comments_title, count), pal.secondary)
        }
        Spacer(Modifier.height(6.dp))
        when {
            isLoading -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = pal.ink)
            isEmpty -> Text(
                stringResource(R.string.no_comments_yet),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = pal.tertiary),
            )
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

// ── Composer / sheets / toast ────────────────────────────────────────────────

@Composable
private fun CuratedIssueCommentComposer(
    look: StyleLook,
    isSending: Boolean,
    attachments: List<com.pockethub.ui.repo.IssueAttachment>,
    onAddImage: (Uri) -> Unit,
    onRemoveAttachment: (Long) -> Unit,
    onPost: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    var text by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).imePadding()) {
        if (jewel) Eyebrow("comment", pal.tertiary)
        if (jewel) Spacer(Modifier.height(6.dp))
        val fieldShape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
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
        AttachmentBar(
            attachments = attachments,
            enabled = !isSending,
            onAddImage = onAddImage,
            onRemove = onRemoveAttachment,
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
                enabled = !isSending && (text.isNotBlank() || attachments.isNotEmpty()),
                onClick = {
                    if (text.isNotBlank() || attachments.isNotEmpty()) {
                        onPost(text.trim())
                        text = ""
                    }
                },
            )
        }
    }
}

@Composable
private fun CuratedCommentEditSheet(
    look: StyleLook,
    initialBody: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    var body by remember { mutableStateOf(initialBody) }
    CuratedSheet(look = look, onDismiss = onDismiss) {
        CuratedSheetTitle(look, stringResource(R.string.comment_edit_title))
        val shape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
        BasicTextField(
            value = body,
            onValueChange = { body = it },
            textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.ink),
            cursorBrush = SolidColor(pal.ink),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(160.dp)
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
                onClick = { onSave(body.trim()) },
            )
        }
    }
}

/**
 * Edit sheet for the issue itself — title, body, labels / assignees /
 * milestones. Metadata pickers stay the shared legacy composables (they are
 * Material and match the curated colour scheme); only the frame is curated.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun CuratedIssueEditSheet(
    look: StyleLook,
    issue: Issue,
    availableLabels: List<Issue.Label>,
    milestones: List<Issue.Milestone>,
    assignableUsers: List<com.pockethub.data.model.User>,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>, List<String>, Int?) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    var title by remember(issue.id) { mutableStateOf(issue.title) }
    var body by remember(issue.id) { mutableStateOf(issue.body.orEmpty()) }
    var labels by remember(issue.id) { mutableStateOf(issue.labels.map { it.name }.toSet()) }
    var assignees by remember(issue.id) { mutableStateOf(issue.assignees.map { it.login }.toMutableSet()) }
    var milestone by remember(issue.id) { mutableStateOf(issue.milestone?.number) }
    CuratedSheet(look = look, onDismiss = onDismiss) {
        CuratedSheetTitle(look, stringResource(R.string.issue_edit_title))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CuratedSheetField(look, title, { title = it }, stringResource(R.string.hint_issue_title), enabled = !isSaving)
            CuratedSheetField(look, body, { body = it }, stringResource(R.string.hint_issue_body), enabled = !isSaving, minHeight = 96.dp)
            if (availableLabels.isNotEmpty()) {
                Eyebrow(stringResource(R.string.issue_labels), pal.tertiary)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableLabels.forEach { label ->
                        androidx.compose.material3.FilterChip(
                            selected = label.name in labels,
                            onClick = { labels = if (label.name in labels) labels - label.name else labels + label.name },
                            label = { Text(label.name, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp)) },
                            enabled = !isSaving,
                        )
                    }
                }
            }
            if (assignableUsers.isNotEmpty()) {
                Eyebrow("@mentions / assignees", pal.tertiary)
                com.pockethub.ui.components.AssigneePicker(
                    users = assignableUsers,
                    selected = assignees.toList(),
                    enabled = !isSaving,
                    onToggle = { login ->
                        assignees = if (login in assignees) (assignees - login).toMutableSet()
                        else (assignees + login).toMutableSet()
                    },
                )
            }
            if (milestones.isNotEmpty()) {
                Eyebrow(stringResource(R.string.issue_milestone), pal.tertiary)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.FilterChip(
                        selected = milestone == null,
                        onClick = { milestone = null },
                        label = { Text(stringResource(R.string.issue_no_milestone), style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp)) },
                        enabled = !isSaving,
                    )
                    milestones.forEach { item ->
                        androidx.compose.material3.FilterChip(
                            selected = milestone == item.number,
                            onClick = { milestone = item.number },
                            label = { Text(item.title, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp)) },
                            enabled = !isSaving,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CuratedSheetButton(
                look = look,
                label = stringResource(R.string.action_cancel),
                primary = false,
                enabled = !isSaving,
                modifier = Modifier.weight(1f),
                onClick = onDismiss,
            )
            CuratedSheetButton(
                look = look,
                label = stringResource(R.string.action_save),
                primary = true,
                enabled = title.isNotBlank() && !isSaving,
                modifier = Modifier.weight(1f),
                onClick = { onSave(title.trim(), body, labels.toList(), assignees.toList(), milestone) },
            )
        }
    }
}

@Composable
private fun CuratedSheetField(
    look: StyleLook,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    minHeight: androidx.compose.ui.unit.Dp = 44.dp,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) 18.dp else 12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.ink),
        cursorBrush = SolidColor(pal.ink),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = minHeight)
                    .clip(shape)
                    .background(if (jewel) pal.plate else pal.well)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary))
                Spacer(Modifier.height(4.dp))
                inner()
            }
        },
    )
}

/** One-line action toast, pinned above the navigation bar. */
@Composable
private fun BoxScopeCuratedIssueToast(look: StyleLook, message: String) {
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

@Composable
private fun CuratedIssueToast(look: StyleLook, message: String) {
    BoxScopeCuratedIssueToast(look, message)
}

/**
 * Lazy list body as a plain [LazyListScope] extension. The screen reads every
 * state value up front and passes them in as parameters; item lambdas only
 * invoke composables (which have their own scope).
 */
private fun LazyListScope.curatedIssueItems(
    look: StyleLook,
    owner: String,
    repo: String,
    issueNumber: Int,
    vm: IssueDetailViewModel,
    issue: Issue?,
    error: String?,
    comments: List<GitHubApi.IssueComment>,
    isSendingComment: Boolean,
    isTogglingState: Boolean,
    isLoadingComments: Boolean,
    isLoadingMoreComments: Boolean,
    hasMoreComments: Boolean,
    commentsError: String?,
    events: List<GitHubApi.IssueEvent>,
    eventsError: String?,
    showLoading: Boolean,
    showError: Boolean,
    guestGuard: (LoginReason, () -> Unit) -> Unit,
    onBack: () -> Unit,
    onNavigateToUser: (String) -> Unit,
    onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit,
    onToggleEdit: () -> Unit,
    onEditComment: (Long, String) -> Unit,
    onDeleteComment: (Long) -> Unit,
    onNotice: (String) -> Unit,
    isSaving: Boolean,
    isLocking: Boolean,
    currentLogin: String?,
    viewerReactions: Map<Long, Map<String, Long>>,
    busyComments: Set<Long>,
    commentAttachments: List<com.pockethub.ui.repo.IssueAttachment>,
    isGuest: Boolean,
) {
    val pal = look.palette
    val margin = look.metrics.margin

    item(key = "ci_header") {
        val view = LocalView.current
        val context = LocalContext.current
        CuratedIssueHeader(
            look = look,
            owner = owner,
            repo = repo,
            number = issueNumber,
            issue = issue,
            isLocking = isLocking,
            isSaving = isSaving,
            isTogglingState = isTogglingState,
            onBack = { Haptics.tick(view); onBack() },
            onLock = { guestGuard(LoginReason.COMMENT) { vm.toggleLock() } },
            onEdit = onToggleEdit,
            onOpenBrowser = { issue?.htmlUrl?.let { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } },
        )
    }

    if (showLoading) {
        item(key = "ci_loading") {
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = pal.ink)
            }
        }
    }

    if (showError) {
        item(key = "ci_error") {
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
                    onClick = { vm.retry(owner, repo, issueNumber) },
                )
            }
        }
    }

    if (issue == null) return

    item(key = "ci_body") {
        CuratedIssueBodyTile(look = look, issue = issue, repoContext = "$owner/$repo", onLinkClick = onLinkClick)
    }
    item(key = "ci_actions") {
        CuratedIssueStateActions(
            look = look,
            issue = issue,
            isTogglingState = isTogglingState,
            isLocking = isLocking,
            onToggleState = { guestGuard(LoginReason.COMMENT) { vm.toggleIssueState() } },
            onToggleLock = { guestGuard(LoginReason.COMMENT) { vm.toggleLock() } },
        )
    }
    item(key = "ci_comments_heading") {
        CuratedIssueCommentsHeading(
            look = look,
            count = comments.size,
            isLoading = comments.isEmpty() && isLoadingComments,
            isEmpty = comments.isEmpty() && commentsError == null,
            error = commentsError,
            modifier = Modifier.padding(horizontal = margin).padding(top = 8.dp),
        )
    }
    items(comments, key = { "ci_comment-${owner}-${repo}-${it.id}" }, contentType = { "comment" }) { comment ->
        val context = LocalContext.current
        val state = CommentUiState(
            comment = comment,
            repoContext = "$owner/$repo",
            isMine = currentLogin != null && comment.user?.login == currentLogin,
            viewerReactions = viewerReactions[comment.id].orEmpty(),
            isReacting = comment.id in busyComments,
        )
        LaunchedEffect(comment.id, currentLogin, comment.reactions) {
            vm.loadCommentReactions(comment.id)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            CommentItem(
                state = state,
                onNavigateToUser = onNavigateToUser,
                onLinkClick = onLinkClick,
                onCopy = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("comment", state.comment.body))
                    onNotice("Copied")
                },
                onEdit = { onEditComment(state.comment.id, state.comment.body) },
                onDelete = { onDeleteComment(state.comment.id) },
                onAddReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                onRemoveReaction = { content -> guestGuard(LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
            )
        }
    }
    if (hasMoreComments || commentsError != null) {
        item(key = "ci_comments_footer") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                commentsError?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (isLoadingMoreComments || isLoadingComments) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = pal.ink)
                    } else {
                        CuratedSheetButton(
                            look = look,
                            label = stringResource(if (commentsError != null) R.string.action_retry else R.string.load_more_comments),
                            primary = false,
                            onClick = { vm.retryComments() },
                        )
                    }
                }
            }
        }
    }
    if (events.isNotEmpty()) {
        item(key = "ci_events_heading") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin).padding(top = 8.dp)) {
                Hairline(color = pal.rule)
                Spacer(Modifier.height(10.dp))
                Eyebrow(stringResource(R.string.issue_activity), pal.tertiary)
            }
        }
        items(events.chunked(8), key = { "ci_events-${it.first().id}" }, contentType = { "events" }) { group ->
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                group.forEach { event -> SharedIssueEventRow(event, onNavigateToUser) }
            }
        }
    }
    eventsError?.let { message ->
        item(key = "ci_events_error") {
            Column(Modifier.fillMaxWidth().padding(horizontal = margin)) {
                Text(message, style = MaterialTheme.typography.bodySmall, color = pal.secondary)
                CuratedSheetButton(look = look, label = stringResource(R.string.action_retry), primary = false, onClick = vm::loadTimelineEvents)
            }
        }
    }
    item(key = "ci_comment_input-$owner/$repo#$issueNumber") {
        if (isGuest) {
            com.pockethub.ui.components.GuestCommentHint()
        } else {
            CuratedIssueCommentComposer(
                look = look,
                isSending = isSendingComment,
                attachments = commentAttachments,
                onAddImage = vm::addCommentAttachment,
                onRemoveAttachment = vm::removeCommentAttachment,
                onPost = { body -> vm.postComment(body) { } },
            )
        }
    }
}
