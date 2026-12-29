package com.pockethub.ui.repo

import com.pockethub.R

import androidx.compose.ui.res.stringResource

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.saveable.rememberSaveable
import com.pockethub.ui.components.CommentUiState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.ui.components.CommentItem
import com.pockethub.ui.components.rememberContrastColor
import com.pockethub.ui.markdown.MarkdownText
import com.pockethub.ui.components.PhAsyncImage
import kotlinx.coroutines.launch
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssueDetailScreen(
    owner: String,
    repo: String,
    issueNumber: Int,
    onNavigateToRepo: (String, String) -> Unit = { _, _ -> },
    onNavigateToUser: (String) -> Unit = {},
    /** 仓库文件(blob/文档)打开 app 内查看器。 */
    onNavigateToFile: (String, String, String, String?) -> Unit = { o, r, _, _ -> onNavigateToRepo(o, r) },
    /** 仓库指定 tab(issues/pulls/releases/…)。 */
    onNavigateToRepoTab: (String, String, String?) -> Unit = { o, r, _ -> onNavigateToRepo(o, r) },
    /** GitHub 站内链接跨仓库跳转(AppNavigation 传全局路由)。 */
    onNavigateToIssue: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToPR: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToCommit: (String, String, String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    vm: IssueDetailViewModel = hiltViewModel(),
    downloadVm: com.pockethub.ui.download.DownloadViewModel = hiltViewModel(),
) {
    val curatedLook = com.pockethub.ui.theme.currentStyleLook()
    if (curatedLook != null) {
        com.pockethub.ui.curated.CuratedIssueDetailScreen(
            owner = owner,
            repo = repo,
            issueNumber = issueNumber,
            look = curatedLook,
            onNavigateToRepo = onNavigateToRepo,
            onNavigateToUser = onNavigateToUser,
            onNavigateToFile = onNavigateToFile,
            onNavigateToRepoTab = onNavigateToRepoTab,
            onNavigateToIssue = onNavigateToIssue,
            onNavigateToPR = onNavigateToPR,
            onNavigateToCommit = onNavigateToCommit,
            onBack = onBack,
            vm = vm,
            downloadVm = downloadVm,
        )
        return
    }
    val issue by vm.issue.collectAsStateWithLifecycle()
    val comments by vm.comments.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val isSendingComment by vm.isSendingComment.collectAsStateWithLifecycle()
    val guestGuard = com.pockethub.ui.components.rememberGuestGuard()
    val isTogglingState by vm.isTogglingState.collectAsStateWithLifecycle()
    val isSaving by vm.isSaving.collectAsStateWithLifecycle()
    val isLocking by vm.isLocking.collectAsStateWithLifecycle()
    val repositoryLabels by vm.repositoryLabels.collectAsStateWithLifecycle()
    val milestones by vm.milestones.collectAsStateWithLifecycle()
    val assignableUsers by vm.assignableUsers.collectAsStateWithLifecycle()
    val metadataLoading by vm.metadataLoading.collectAsStateWithLifecycle()
    val metadataError by vm.metadataError.collectAsStateWithLifecycle()
    val hasMoreComments by vm.hasMoreComments.collectAsStateWithLifecycle()
    val isLoadingComments by vm.isLoadingComments.collectAsStateWithLifecycle()
    val isLoadingMoreComments by vm.isLoadingMoreComments.collectAsStateWithLifecycle()
    val commentsError by vm.commentsError.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val eventsError by vm.eventsError.collectAsStateWithLifecycle()
    val eventGroups = remember(events) { events.chunked(8) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit =
        com.pockethub.ui.markdown.rememberGitHubLinkHandler(
            com.pockethub.ui.markdown.GitHubLinkNav(
                owner = owner,
                repo = repo,
                onRepo = onNavigateToRepoTab,
                onFile = onNavigateToFile,
                onIssue = onNavigateToIssue,
                onPull = onNavigateToPR,
                onCommit = onNavigateToCommit,
                onUser = onNavigateToUser,
                // Release assets / raw files linked inside an issue body go
                // straight into the in-app download manager.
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

    // Show action results as snackbar
    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.clearActionMessage()
        }
    }

    LaunchedEffect(owner, repo, issueNumber) {
        vm.loadIssue(owner, repo, issueNumber)
    }
    LaunchedEffect(showEditDialog, owner, repo) {
        if (showEditDialog) vm.loadMetadata(owner, repo)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("#$issueNumber", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    // Lock / unlock conversation — visible to repo collaborators.
                    // Mirrors GitHub web's "Lock conversation" affordance. Disabled
                    // while a request is in flight or another mutating action runs.
                    val locked = issue?.locked == true
                    IconButton(
                        onClick = { vm.toggleLock() },
                        enabled = issue != null && !isLocking && !isSaving && !isTogglingState,
                    ) {
                        if (isLocking) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                if (locked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                contentDescription = stringResource(
                                    if (locked) R.string.issue_unlock_action else R.string.issue_lock_action
                                ),
                            )
                        }
                    }
                    IconButton(onClick = { showEditDialog = true }, enabled = issue != null && !isSaving) {
                        Icon(Icons.Outlined.Edit, contentDescription = stringResource(R.string.action_edit_issue))
                    }
                    // Open in browser
                    IconButton(onClick = {
                        issue?.htmlUrl?.let { url ->
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.cd_open_in_browser))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (isLoading && issue == null) {
            com.pockethub.ui.components.SkeletonList(Modifier.padding(padding).fillMaxSize(), rows = 8, topPadding = 8.dp)
            return@Scaffold
        }

        if (issue == null && error != null) {
            Column(
                Modifier.padding(padding).fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.loading_failed), style = MaterialTheme.typography.titleMedium)
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.retry(owner, repo, issueNumber) }) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_retry))
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            state = com.pockethub.ui.components.rememberRestorableListState(contentReady = issue != null),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            issue?.let { data ->
                item(key = "issue-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Title + state badge
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(data.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            val stateColor = if (data.state == "open") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            Box(
                                Modifier.clip(CircleShape)
                                    .background(stateColor.copy(alpha = 0.12f), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(stringResource(if (data.state == "open") R.string.issue_state_open else R.string.issue_state_closed), style = MaterialTheme.typography.labelSmall, color = stateColor)
                            }
                        }

                        // Author info
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val user = data.user
                            if (user != null) {
                                PhAsyncImage(
                                    model = user.avatarUrl,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp).clip(CircleShape)
                                        .clickable { onNavigateToUser(user.login) },
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    user.login,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.clickable { onNavigateToUser(user.login) },
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(
                                stringResource(R.string.issue_meta, data.number, data.comments),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // Labels — text color auto-picks black / white for contrast
                        // against the label's hex background (GitHub computes the same way).
                        if (data.labels.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                data.labels.take(5).forEach { label ->
                                    val bg = runCatching { androidx.compose.ui.graphics.Color(("FF" + (label.color ?: "888888")).toLong(16)) }.getOrDefault(MaterialTheme.colorScheme.secondaryContainer)
                                    val textColor = rememberContrastColor(bg)
                                    Text(
                                        label.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor,
                                        modifier = Modifier
                                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp))
                                            .background(bg)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        if (data.milestone != null || data.assignees.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                data.milestone?.let { milestone ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Label, null, Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(Modifier.width(4.dp))
                                        Text(milestone.title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                data.assignees.take(4).forEach { assignee ->
                                    PhAsyncImage(model = assignee.avatarUrl, contentDescription = assignee.login,
                                        modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onNavigateToUser(assignee.login) })
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))

                        // State toggle button
                        OutlinedButton(
                            onClick = { vm.toggleIssueState() },
                            enabled = !isTogglingState,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isTogglingState) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                if (data.state == "open") {
                                    Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_close_issue))
                                } else {
                                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.action_reopen_issue))
                                }
                            }
                        }

                    }
                }
                item(key = "issue-body") {
                    MarkdownText(
                        markdown = data.body ?: stringResource(R.string.no_description),
                        modifier = Modifier.fillMaxWidth(),
                        repoContext = "$owner/$repo",
                        onLinkClick = onLinkClick,
                    )
                }
                item(key = "comments-heading") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Text(stringResource(R.string.comments_title, comments.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        if (comments.isEmpty() && isLoadingComments) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else if (comments.isEmpty() && commentsError == null) {
                            Text(stringResource(R.string.no_comments_yet), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                items(comments, key = { "comment-${owner}-${repo}-${it.id}" }, contentType = { "comment" }) { comment ->
                    val currentLogin by vm.currentLogin.collectAsStateWithLifecycle()
                    val viewerReactions by vm.viewerReactions.collectAsStateWithLifecycle()
                    val busyComments by vm.busyComments.collectAsStateWithLifecycle()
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
                    CommentItem(
                        state = state,
                        onNavigateToUser = onNavigateToUser,
                        onLinkClick = onLinkClick,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("comment", state.comment.body))
                            scope.launch { snackbarHostState.showSnackbar("Copied") }
                        },
                        onEdit = { editingCommentId = state.comment.id; editingBody = state.comment.body },
                        onDelete = { pendingDeleteId = state.comment.id },
                        onAddReaction = { content -> guestGuard(com.pockethub.ui.components.LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                        onRemoveReaction = { content -> guestGuard(com.pockethub.ui.components.LoginReason.REACTION) { vm.toggleReaction(state.comment.id, content) } },
                    )
                }
                if (hasMoreComments || commentsError != null) {
                    item(key = "comments-footer") {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            commentsError?.let { message ->
                                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                if (isLoadingMoreComments || isLoadingComments) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    TextButton(onClick = { vm.retryComments() }) {
                                        Text(stringResource(if (commentsError != null) R.string.action_retry else R.string.load_more_comments))
                                    }
                                }
                            }
                        }
                    }
                }
                if (events.isNotEmpty()) {
                    item(key = "events-heading") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            HorizontalDivider()
                            Text(stringResource(R.string.issue_activity), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    // Small groups retain the compact spacing of the timeline
                    // while keeping large activity histories out of composition.
                    items(eventGroups, key = { "events-${it.first().id}" }, contentType = { "events" }) { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            group.forEach { event -> com.pockethub.ui.components.IssueEventRow(event, onNavigateToUser) }
                        }
                    }
                }
                eventsError?.let { message ->
                    item(key = "events-error") {
                        Column {
                            Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = vm::loadTimelineEvents) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
                item(key = "comment-input-$owner/$repo#$issueNumber") {
                    val commentAttachments by vm.commentAttachments.collectAsStateWithLifecycle()
                    if (com.pockethub.ui.components.LocalGuestMode.current) {
                        com.pockethub.ui.components.GuestCommentHint()
                    } else CommentInputBox(
                        isSending = isSendingComment,
                        attachments = commentAttachments,
                        onAddImage = vm::addCommentAttachment,
                        onRemoveAttachment = vm::removeCommentAttachment,
                        onPost = { body -> vm.postComment(body) { } },
                    )
                }
            }
        }
    }
    if (showEditDialog && issue != null) {
        IssueEditDialog(
            issue = issue!!,
            availableLabels = repositoryLabels,
            milestones = milestones,
            assignableUsers = assignableUsers,
            isSaving = isSaving,
            metadataLoading = metadataLoading,
            metadataError = metadataError,
            onRetryMetadata = { vm.loadMetadata(owner, repo) },
            onDismiss = { if (!isSaving) showEditDialog = false },
            onSave = { title, body, labels, assignees, milestone ->
                showEditDialog = false
                vm.saveIssue(title, body, labels, assignees, milestone)
            },
        )
    }
    editingCommentId?.let { id ->
        EditCommentDialog(
            initialBody = editingBody,
            onDismiss = { editingCommentId = null },
            onSave = { newBody ->
                vm.editComment(id, newBody)
                editingCommentId = null
            },
        )
    }
    pendingDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.comment_delete_confirm_title)) },
            text = { Text(stringResource(R.string.comment_delete_confirm_message)) },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteComment(id)
                        pendingDeleteId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun IssueEditDialog(
    issue: com.pockethub.data.model.Issue,
    availableLabels: List<com.pockethub.data.model.Issue.Label>,
    milestones: List<com.pockethub.data.model.Issue.Milestone>,
    assignableUsers: List<com.pockethub.data.model.User>,
    isSaving: Boolean,
    metadataLoading: Boolean,
    metadataError: String?,
    onRetryMetadata: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>, List<String>, Int?) -> Unit,
) {
    var title by remember(issue.id) { mutableStateOf(issue.title) }
    var body by remember(issue.id) { mutableStateOf(issue.body.orEmpty()) }
    var labels by remember(issue.id) { mutableStateOf(issue.labels.map { it.name }.toSet()) }
    var assignees by remember(issue.id) { mutableStateOf(issue.assignees.map { it.login }.toMutableSet()) }
    var milestone by remember(issue.id) { mutableStateOf(issue.milestone?.number) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.issue_edit_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.hint_issue_title)) }, enabled = !isSaving, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(body, { body = it }, label = { Text(stringResource(R.string.hint_issue_body)) }, enabled = !isSaving, modifier = Modifier.fillMaxWidth(), minLines = 4)
                if (metadataLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                metadataError?.let { message ->
                    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onRetryMetadata, enabled = !metadataLoading) { Text(stringResource(R.string.action_retry)) }
                }
                if (availableLabels.isNotEmpty()) {
                    Text(stringResource(R.string.issue_labels), style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                        availableLabels.forEach { label ->
                            androidx.compose.material3.FilterChip(selected = label.name in labels, onClick = {
                                labels = if (label.name in labels) labels - label.name else labels + label.name
                            }, label = { Text(label.name) }, enabled = !isSaving)
                        }
                    }
                }
                com.pockethub.ui.components.AssigneePicker(
                    users = assignableUsers,
                    selected = assignees.toList(),
                    enabled = !isSaving,
                    onToggle = { login ->
                        assignees = if (login in assignees) (assignees - login).toMutableSet()
                        else (assignees + login).toMutableSet()
                    },
                )
                if (milestones.isNotEmpty()) {
                    Text(stringResource(R.string.issue_milestone), style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.FilterChip(selected = milestone == null, onClick = { milestone = null }, label = { Text(stringResource(R.string.issue_no_milestone)) }, enabled = !isSaving)
                        milestones.forEach { item -> androidx.compose.material3.FilterChip(selected = milestone == item.number, onClick = { milestone = item.number }, label = { Text(item.title) }, enabled = !isSaving) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(title.trim(), body, labels.toList(), assignees.toList(), milestone) }, enabled = title.isNotBlank() && !isSaving) { if (isSaving) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.action_save)) } },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !isSaving) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentInputBox(
    isSending: Boolean,
    attachments: List<IssueAttachment>,
    onAddImage: (android.net.Uri) -> Unit,
    onRemoveAttachment: (Long) -> Unit,
    onPost: (String) -> Unit,
) {
    var commentText by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxWidth().imePadding()) {
        OutlinedTextField(
            value = commentText,
            onValueChange = { commentText = it },
            label = { Text(stringResource(R.string.comment_placeholder)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            enabled = !isSending,
        )
        Spacer(Modifier.height(8.dp))
        AttachmentBar(
            attachments = attachments,
            enabled = !isSending,
            onAddImage = onAddImage,
            onRemove = onRemoveAttachment,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSending) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Button(
                onClick = {
                    if (commentText.isNotBlank() || attachments.isNotEmpty()) {
                        onPost(commentText.trim())
                        commentText = ""
                    }
                },
                enabled = !isSending && (commentText.isNotBlank() || attachments.isNotEmpty()),
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_comment))
            }
        }
    }
}

@Composable
private fun EditCommentDialog(
    initialBody: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var body by remember { mutableStateOf(initialBody) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.comment_edit_title)) },
        text = {
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                label = { Text(stringResource(R.string.comment_placeholder)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
            )
        },
        confirmButton = {
            Button(onClick = { onSave(body.trim()) }, enabled = body.isNotBlank()) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

/**
 * One timeline event row — labeled / assigned / closed / reopened / referenced / etc.
 * Renders an icon + actor login + short human-readable description + relative-ish timestamp.
 */
@Composable
private fun IssueEventRow(
    event: com.pockethub.data.remote.GitHubApi.IssueEvent,
    onNavigateToUser: (String) -> Unit,
) {
    com.pockethub.ui.components.IssueEventRow(event, onNavigateToUser)
}
