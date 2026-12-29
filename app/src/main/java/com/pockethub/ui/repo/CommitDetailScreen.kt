package com.pockethub.ui.repo

import com.pockethub.R

import androidx.compose.ui.res.stringResource

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.components.PhAsyncImage
import com.pockethub.ui.theme.semanticColors
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommitDetailScreen(
    owner: String,
    repo: String,
    sha: String,
    onNavigateToUser: (String) -> Unit = {},
    /** GitHub 站内链接跳转(commit message 引用 issue/PR/其他仓库)。 */
    onNavigateToRepo: (String, String) -> Unit = { _, _ -> },
    onNavigateToFile: (String, String, String, String?) -> Unit = { o, r, _, _ -> onNavigateToRepo(o, r) },
    onNavigateToRepoTab: (String, String, String?) -> Unit = { o, r, _ -> onNavigateToRepo(o, r) },
    onNavigateToIssue: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToPR: (String, String, Int) -> Unit = { _, _, _ -> },
    onNavigateToCommit: (String, String, String) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
    vm: CommitDetailViewModel = hiltViewModel(),
    downloadVm: com.pockethub.ui.download.DownloadViewModel = hiltViewModel(),
) {
    val curatedLook = com.pockethub.ui.theme.currentStyleLook()
    if (curatedLook != null) {
        com.pockethub.ui.curated.CuratedCommitDetailScreen(
            owner = owner,
            repo = repo,
            sha = sha,
            look = curatedLook,
            onNavigateToUser = onNavigateToUser,
            onNavigateToRepo = onNavigateToRepo,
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
    var commentsRequested by rememberSaveable(owner, repo, sha) { mutableStateOf(false) }
    val commentDraft = rememberSaveable(owner, repo, sha) { mutableStateOf("") }
    var pendingFile by rememberSaveable(owner, repo, sha) { mutableStateOf<String?>(null) }
    var pendingLine by rememberSaveable(owner, repo, sha) { mutableStateOf<Int?>(null) }
    var lineDraft by rememberSaveable(owner, repo, sha) { mutableStateOf("") }
    // Revert-to-parent state: gate the button on push permission + a parent SHA.
    val repoInfo by vm.repoInfo.collectAsStateWithLifecycle()
    val isReverting by vm.isReverting.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val dateFmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault()) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Confirmation dialog state for the "revert to parent" destructive action.
    var showRevertDialog by rememberSaveable(owner, repo, sha) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val revertEnabled = remember(commit, repoInfo) {
        // Need: a parent SHA to roll back to, and push permission on the repo.
        // Also require repoInfo to be loaded — its absence just keeps the button
        // disabled rather than showing a confusing rejection.
        commit?.parents?.isNotEmpty() == true &&
            repoInfo?.permissions?.push == true
    }

    LaunchedEffect(owner, repo, sha) { vm.load(owner, repo, sha) }

    LaunchedEffect(owner, repo, sha, commentsRequested, readRevision) {
        if (commentsRequested) vm.loadComments()
    }
    LaunchedEffect(actionMessage) {
        actionMessage?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearActionMessage()
        }
    }
    LaunchedEffect(commentError) {
        commentError?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearCommentError()
        }
    }

    val commentFile = pendingFile
    val commentLine = pendingLine
    if (commentFile != null && commentLine != null) {
        CommitLineCommentDialog(
            filename = commentFile,
            line = commentLine,
            body = lineDraft,
            vm = vm,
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
        // Show exactly where the branch will land: the parent commit's short SHA.
        val parentSha = commit?.parents?.firstOrNull()?.sha.orEmpty()
        AlertDialog(
            onDismissRequest = { if (!isReverting) showRevertDialog = false },
            title = { Text(stringResource(R.string.cd_revert_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.cd_revert_message))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.cd_revert_target, sha.take(7), parentSha.take(7).ifEmpty { "?" }),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isReverting && parentSha.isNotEmpty(),
                    onClick = {
                        // Fire the revert from a coroutine scoped to this composable;
                        // dialog stays open showing the disabled confirm button
                        // until the suspend call returns, then we dismiss + snackbar.
                        scope.launch {
                            val err = vm.revert(owner, repo, sha)
                            if (err == null) {
                                showRevertDialog = false
                                snackbarHostState.showSnackbar(context.getString(R.string.cd_revert_success))
                            } else {
                                showRevertDialog = false
                                snackbarHostState.showSnackbar(err)
                            }
                        }
                    },
                ) { Text(stringResource(R.string.cd_revert_confirm)) }
            },
            dismissButton = {
                TextButton(enabled = !isReverting, onClick = { showRevertDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        sha.take(7),
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { showRevertDialog = true }, enabled = revertEnabled && !isReverting) {
                        if (isReverting) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            // Use AutoMirrored ArrowBack as a "rewind one step" glyph —
                            // both available in the extended icon set the project already
                            // pulls in (other screens reuse it for Back) and semantically
                            // close to "go back to the previous commit".
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = stringResource(R.string.cd_revert),
                            )
                        }
                    }
                    IconButton(onClick = {
                        val url = commit?.htmlUrl ?: "https://github.com/$owner/$repo/commit/$sha"
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }) {
                        Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = stringResource(R.string.cd_open_in_browser))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        if (isLoading && commit == null) {
            com.pockethub.ui.components.SkeletonList(Modifier.padding(padding).fillMaxSize(), rows = 8, topPadding = 8.dp)
            return@Scaffold
        }

        if (commit == null && error != null) {
            Column(
                Modifier.padding(padding).fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.loading_failed), style = MaterialTheme.typography.titleMedium)
                Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { vm.retry(owner, repo, sha) }) { Text(stringResource(R.string.action_retry)) }
            }
            return@Scaffold
        }

        val data = commit ?: return@Scaffold

        LazyColumn(
            state = com.pockethub.ui.components.rememberRestorableListState(contentReady = commit != null),
            modifier = Modifier.padding(padding).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Commit message + author header
            item(key = "header") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        data.commit?.message?.substringBefore("\n") ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    data.commit?.message?.substringAfter("\n", "")?.takeIf { it.isNotBlank() }?.let { body ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            body.trim(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val login = data.author?.login
                        if (data.author?.avatarUrl != null) {
                            PhAsyncImage(
                                model = data.author.avatarUrl,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .then(if (login != null) Modifier.clickable { onNavigateToUser(login) } else Modifier),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            login ?: data.commit?.author?.name ?: stringResource(R.string.unknown),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = if (login != null) Modifier.clickable { onNavigateToUser(login) } else Modifier,
                        )
                        Spacer(Modifier.width(8.dp))
                        data.commit?.author?.date?.let { dateStr ->
                            Text(
                                dateFmt.format(parseIsoDateTime(dateStr)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    // Stats + parents
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val stats = data.stats
                        if (stats != null) {
                            Text(
                                stringResource(R.string.commit_additions_deletions, stats.additions, stats.deletions),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            stringResource(R.string.commit_files_changed, data.files.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    data.parents.firstOrNull()?.let { parent ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            stringResource(R.string.commit_parent, parent.sha.take(7)),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider()
                }
            }

            // Changed files
            items(data.files, key = { it.filename }, contentType = { "commit-file" }) { file ->
                CommitFileCard(
                    key = "$owner/$repo/$sha/${file.filename}",
                    file = file,
                    onLineComment = { line ->
                        pendingFile = file.filename
                        pendingLine = line
                        lineDraft = ""
                    },
                )
            }

            // Commit comments section (GitHub web "Comments on this commit")
            item(key = "comments_header") {
                LaunchedEffect(Unit) { commentsRequested = true }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        stringResource(R.string.commit_comments, comments.size),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (commentsLoading) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                }
            }

            if (commentsError != null && comments.isEmpty()) {
                item(key = "comments_error") {
                    Column(
                        Modifier
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(stringResource(R.string.loading_failed), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            commentsError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { vm.retryComments() }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }
                }
            } else if (comments.isEmpty() && !commentsLoading && commentsRequested) {
                item(key = "comments_empty") {
                    Text(
                        stringResource(R.string.commit_no_comments),
                        Modifier.padding(horizontal = 16.dp).padding(vertical = 16.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(comments, key = { it.id }, contentType = { "commit-comment" }) { comment ->
                val commentLinkHandler = com.pockethub.ui.markdown.rememberGitHubLinkHandler(
                    com.pockethub.ui.markdown.GitHubLinkNav(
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
                                    contentType = guessAssetMime(fileName),
                                    sizeBytes = 0L,
                                    repoKey = "$owner/$repo",
                                    releaseTag = "",
                                )
                            )
                        },
                    ),
                )
                CommitCommentItem(comment, dateFmt, owner, repo, onNavigateToUser, onLinkClick = commentLinkHandler)
            }
            if (commentsError != null && comments.isNotEmpty()) {
                item(key = "comments_error") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(commentsError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { vm.retryComments() }) { Text(stringResource(R.string.action_retry)) }
                    }
                }
            }
            if (hasMoreComments && commentsError == null) {
                item(key = "comments_more") {
                    TextButton(
                        onClick = { vm.loadMoreComments() },
                        enabled = !commentsLoading,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (commentsLoading) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.load_more_comments))
                    }
                }
            }

            item(key = "comment_composer") {
                CommitCommentComposer(
                    draft = commentDraft.value,
                    vm = vm,
                    onDraftChange = { commentDraft.value = it },
                    onSubmit = { body ->
                        vm.postComment(owner, repo, sha, body) { commentDraft.value = "" }
                    },
                )
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun CommitFileCard(
    key: String,
    file: GitHubApi.CommitDetail.CommitFile,
    onLineComment: (line: Int) -> Unit,
) {
    var expanded by rememberSaveable(key) { mutableStateOf(false) }
    val statusColor = when (file.status) {
        "added" -> semanticColors().success
        "removed" -> semanticColors().danger
        "renamed" -> semanticColors().warning
        else -> semanticColors().running
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { if (file.patch != null) expanded = !expanded }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (file.status == "removed") Icons.Outlined.Remove else Icons.Outlined.Add,
                contentDescription = file.status,
                modifier = Modifier.size(14.dp),
                tint = statusColor,
            )
            Spacer(Modifier.width(6.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    file.filename,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (file.status == "renamed" && !file.previousFilename.isNullOrBlank()) {
                    Text(
                        "← ${file.previousFilename}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "+${file.additions}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = semanticColors().success,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "−${file.deletions}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = semanticColors().danger,
            )
        }

        if (expanded) {
            Spacer(Modifier.height(8.dp))
            if (file.patch != null) {
                CommitPatchPreview(file.patch, onLineComment)
            } else {
                Text(
                    stringResource(R.string.commit_no_diff),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

}

@Composable
private fun CommitLineCommentDialog(
    filename: String,
    line: Int,
    body: String,
    vm: CommitDetailViewModel,
    onBodyChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    val isSending by vm.isSendingComment.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = { if (!isSending) onDismiss() },
        title = { Text(stringResource(R.string.commit_line_comment_title, filename, line)) },
        text = {
            OutlinedTextField(
                value = body,
                onValueChange = onBodyChange,
                modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                placeholder = { Text(stringResource(R.string.commit_comment_placeholder)) },
                enabled = !isSending,
                minLines = 3,
            )
        },
        confirmButton = {
            Button(enabled = !isSending && body.isNotBlank(), onClick = { onSubmit(body.trim()) }) {
                if (isSending) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.commit_comment_send))
            }
        },
        dismissButton = {
            TextButton(enabled = !isSending, onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

/** Color diff lines: additions green, deletions red, hunk headers blue. (Kept for inline-diff call sites; currently unused.) */
@Suppress("unused")
@Composable
private fun annotateDiff(patch: String): AnnotatedString = buildAnnotatedString {
    val addColor = semanticColors().success
    val delColor = semanticColors().danger
    val hunkColor = semanticColors().running
    patch.split("\n").forEachIndexed { idx, line ->
        if (idx > 0) append("\n")
        when {
            line.startsWith("+++") || line.startsWith("---") ->
                withStyle(SpanStyle(color = hunkColor)) { append(line) }
            line.startsWith("+") ->
                withStyle(SpanStyle(color = addColor)) { append(line) }
            line.startsWith("-") ->
                withStyle(SpanStyle(color = delColor)) { append(line) }
            line.startsWith("@@") ->
                withStyle(SpanStyle(color = hunkColor)) { append(line) }
            else -> append(line)
        }
    }
}

private fun parseIsoDateTime(iso: String): Date =
    runCatching { java.time.OffsetDateTime.parse(iso.trim().replace(" ", "T")) }
        .map { java.util.Date.from(it.toInstant()) }
        .getOrDefault(Date())

@Composable
private fun CommitCommentItem(
    comment: GitHubApi.CommitComment,
    dateFmt: DateFormat,
    owner: String,
    repo: String,
    onNavigateToUser: (String) -> Unit,
    onLinkClick: (String, com.pockethub.ui.markdown.LinkKind) -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val login = comment.user?.login
            if (comment.user?.avatarUrl != null) {
                PhAsyncImage(
                    model = comment.user.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .then(if (login != null) Modifier.clickable { onNavigateToUser(login) } else Modifier),
                )
                Spacer(Modifier.width(8.dp))
            }
        Text(
            login ?: stringResource(R.string.unknown),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = if (login != null) Modifier.clickable { onNavigateToUser(login) } else Modifier,
        )
        Spacer(Modifier.width(8.dp))
        comment.createdAt?.let { dateStr ->
            Text(
                dateFmt.format(parseIsoDateTime(dateStr)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

@Composable
private fun CommitCommentComposer(
    draft: String,
    vm: CommitDetailViewModel,
    onDraftChange: (String) -> Unit,
    onSubmit: (String) -> Unit,
) {
    val isSending by vm.isSendingComment.collectAsStateWithLifecycle()
    Column(
        Modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            placeholder = { Text(stringResource(R.string.commit_comment_placeholder)) },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            enabled = !isSending,
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    if (draft.isNotBlank() && !isSending) {
                        onSubmit(draft.trim())
                    }
                },
                enabled = draft.isNotBlank() && !isSending,
            ) {
                if (isSending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                } else {
                    Icon(
                        Icons.AutoMirrored.Outlined.Send,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(stringResource(R.string.commit_comment_send))
            }
        }
    }
}
