package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pockethub.R
import com.pockethub.data.remote.GitHubApi
import com.pockethub.ui.repo.WorkflowLogViewModel
import com.pockethub.ui.repo.WorkflowRunDetailViewModel
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.currentStyleLook
import com.pockethub.ui.theme.semanticColors

// ── Shared bits ──────────────────────────────────────────────────────────────

/**
 * Curated chrome for the workflow screens: a curated masthead replaces the
 * legacy Material TopAppBar while the body below stays legacy-Material.
 * Keeps the transition to Ink/Jewel purely additive.
 */
@Composable
internal fun CuratedWorkflowMasthead(
    look: StyleLook,
    eyebrow: String,
    onBack: () -> Unit,
    lead: String? = null,
    payload: String? = null,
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
            CuratedWorkflowCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(10.dp))
            Eyebrow(eyebrow, pal.secondary, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(if (jewel) 12.dp else 8.dp))
        if (jewel) {
            JewelHeadline(lead = lead ?: "", payload = payload ?: "", payloadColor = pal.accent, color = pal.ink)
        } else {
            InkDisplay(lead ?: eyebrow, color = pal.ink)
        }
    }
}

@Composable
internal fun CuratedWorkflowCircleButton(
    look: StyleLook,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val size = look.shape.iconButton
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(size)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun CuratedWorkflowStatusPill(look: StyleLook, status: String?, conclusion: String?) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val labelValue = (conclusion ?: status ?: "—").lowercase()
    val ok = labelValue in setOf("success", "completed")
    val bad = labelValue in setOf("failure", "cancelled", "timed_out")
    val bg = when {
        jewel && ok -> pal.jewels[1]
        jewel && bad -> pal.jewels[3]
        jewel -> pal.jewels[0]
        ok -> pal.inverted
        bad -> MaterialTheme.colorScheme.error
        else -> pal.well
    }
    val fg = if (jewel) Color(0xFF0B0B0B) else if (ok || bad) pal.onInverted else pal.secondary
    Text(
        text = labelValue.uppercase(),
        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 10.sp, letterSpacing = 0.6.sp, color = fg),
        modifier = Modifier
            .clip(RoundedCornerShape(look.shape.pill))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

// ── Workflow run detail ──────────────────────────────────────────────────────

@Composable
internal fun CuratedWorkflowRunScreen(
    look: StyleLook,
    owner: String,
    repo: String,
    runId: Long,
    onBack: () -> Unit,
    onOpenLog: (GitHubApi.WorkflowJob) -> Unit,
    vm: WorkflowRunDetailViewModel = hiltViewModel(),
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val run by vm.run.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val loading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val artifacts by vm.artifacts.collectAsStateWithLifecycle()
    val artifactsLoading by vm.artifactsLoading.collectAsStateWithLifecycle()
    val urlContext = androidx.compose.ui.platform.LocalContext.current
    val artifactsError by vm.artifactsError.collectAsStateWithLifecycle()

    // The VM is state-scoped and does NOT load on init — the legacy screen
    // called loadRun/loadArtifacts from its own LaunchedEffect, but this
    // curated branch early-returns before that, which left the page empty.
    LaunchedEffect(owner, repo, runId) {
        vm.loadRun(owner, repo, runId)
        vm.loadArtifacts(owner, repo, runId)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(pal.canvas).navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = look.metrics.bottomInset),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "cwf_masthead") {
            CuratedWorkflowMasthead(
                look = look,
                eyebrow = "$owner/$repo",
                onBack = onBack,
                lead = if (jewel) "Run " else "Run #$runId",
                payload = if (jewel) "#$runId" else null,
            )
        }
        item(key = "cwf_run_card") {
            val r = run
            Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate))
                        .background(pal.plate)
                        .padding(look.metrics.platePadding),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CuratedWorkflowStatusPill(look, status = r?.status, conclusion = r?.conclusion)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = r?.name ?: "#$runId",
                            style = TextStyle(
                                fontFamily = if (jewel) com.pockethub.ui.theme.PlayfairFamily else MonoFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = pal.ink,
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Hairline(color = pal.rule)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MonoLabel("run #${r?.runNumber ?: runId}", pal.secondary, size = 11)
                        Spacer(Modifier.width(10.dp))
                        MonoLabel("jobs ${jobs.size}", pal.secondary, size = 11)
                    }
                    if (r != null) {
                        // Metadata block mirroring the legacy RunHeaderCard:
                        // without it the curated page only showed a title and
                        // "run N / jobs N", which is what the bug report saw.
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CuratedWorkflowMetaPill(look, stringResource(R.string.wf_pill_branch), r.headBranch ?: "—")
                            Spacer(Modifier.width(12.dp))
                            CuratedWorkflowMetaPill(look, stringResource(R.string.wf_pill_event), r.event ?: "—")
                        }
                        Spacer(Modifier.height(4.dp))
                        MonoLabel("sha ${r.headSha?.take(7) ?: "—"}", pal.secondary, size = 10)
                        val dt = r.createdAt?.let { curatedWorkflowDateTime(it) }
                        if (dt != null) {
                            Spacer(Modifier.height(2.dp))
                            MonoLabel(stringResource(R.string.wf_started_at, dt), pal.secondary, size = 10)
                        }
                        // Actions: cancel (active) / re-run (completed) /
                        // open on GitHub — same set as the legacy toolbar.
                        val isActive = r.status == "queued" || r.status == "in_progress"
                        val isCompleted = r.status == "completed"
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isActive) {
                                CuratedWorkflowPillButton(look, stringResource(R.string.action_cancel_run)) { vm.cancelRun() }
                            }
                            if (isCompleted) {
                                CuratedWorkflowPillButton(look, stringResource(R.string.action_rerun_run)) { vm.rerunRun() }
                            }
                            if (!r.htmlUrl.isNullOrBlank()) {
                                CuratedWorkflowPillButton(look, stringResource(R.string.action_open_logs)) {
                                    openUrl(urlContext, r.htmlUrl)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "cwf_if_loading") { if (loading) CuratedWorkflowSpinner(pal.ink) }
        item(key = "cwf_if_error") {
            if (error != null) {
                Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
                    Text(error ?: "", style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary))
                    Spacer(Modifier.height(8.dp))
                    CuratedWorkflowPillButton(look, stringResource(R.string.action_retry)) { vm.retry(owner, repo, runId) }
                }
            }
        }
        items(jobs, key = { "cwf_job-${it.id}" }, contentType = { "job" }) { job ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = look.metrics.margin)
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(look.shape.plate))
                    .background(pal.well)
                    .clickable { onOpenLog(job) }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CuratedWorkflowStatusPill(look, status = job.status, conclusion = job.conclusion)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        job.name.ifBlank { "job ${job.id}" },
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = pal.ink),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MonoLabel(job.runnerName?.takeIf { it.isNotBlank() } ?: "no runner", pal.secondary, size = 11)
                    Spacer(Modifier.weight(1f))
                    if (job.steps.isNotEmpty()) MonoLabel("${job.steps.count { it.conclusion == "success" }}/${job.steps.size} steps", pal.secondary, size = 11)
                }
                // Step list: the legacy screen expands these per step; the
                // curated card shows them inline so failures are obvious.
                job.steps.forEach { step ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(6.dp).clip(CircleShape)
                                .background(curatedWorkflowStepColor(step.conclusion)),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            step.name.ifBlank { "#${step.number}" },
                            style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        item(key = "cwf_artifacts_header") {
            CuratedWorkflowSectionLabel(look, stringResource(R.string.workflow_artifacts_title) + " · ${artifacts.size}")
        }
        if (artifacts.isEmpty() && artifactsLoading) {
            item(key = "cwf_artifacts_spinner") { CuratedWorkflowSpinner(pal.ink) }
        }
        if (artifacts.isEmpty() && artifactsError != null) {
            item(key = "cwf_artifacts_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
                    Text(artifactsError ?: "", style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary))
                    Spacer(Modifier.height(8.dp))
                    CuratedWorkflowPillButton(look, stringResource(R.string.action_retry)) { vm.retryArtifacts(owner, repo, runId) }
                }
            }
        }
        if (artifacts.isEmpty() && !artifactsLoading && artifactsError == null) {
            item(key = "cwf_artifacts_empty") {
                Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
                    Text(
                        stringResource(R.string.workflow_artifacts_empty),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.workflow_artifacts_empty_hint),
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.tertiary),
                    )
                }
            }
        }
        items(artifacts, key = { "cwf_artifact-${it.artifact.id}" }, contentType = { "artifact" }) { ui ->
            val art = ui.artifact
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = look.metrics.margin)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(look.shape.plate))
                    .background(pal.plate)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        art.name,
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.ink),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!art.expired) {
                        Spacer(Modifier.width(8.dp))
                        CuratedWorkflowPillButton(look, stringResource(R.string.workflow_artifact_download)) {
                            vm.downloadArtifact(owner, repo, runId, art)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                MonoLabel(
                    buildString {
                        append(com.pockethub.util.humanBytes(art.sizeInBytes))
                        if (art.expired) append(" · ").append(stringResource(R.string.workflow_artifacts_expired))
                    },
                    if (art.expired) semanticColors().danger else pal.tertiary,
                    size = 10,
                )
            }
        }
    }
}

@Composable
private fun CuratedWorkflowSpinner(color: Color) {
    Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = color)
    }
}

@Composable
private fun CuratedWorkflowSectionLabel(look: StyleLook, label: String) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).padding(top = 6.dp, bottom = 8.dp)) {
        Hairline(color = pal.rule)
        Spacer(Modifier.height(10.dp))
        Eyebrow(label, pal.secondary)
    }
}

@Composable
private fun CuratedWorkflowPillButton(look: StyleLook, label: String, onClick: () -> Unit) {
    val pal = look.palette
    Text(
        text = label,
        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.onInverted),
        modifier = Modifier
            .clip(RoundedCornerShape(look.shape.pill))
            .background(pal.inverted)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

// ── Workflow job log ─────────────────────────────────────────────────────────

@Composable
internal fun CuratedWorkflowLogScreen(
    look: StyleLook,
    owner: String,
    repo: String,
    runId: Long,
    jobId: Long,
    onBack: () -> Unit,
    vm: WorkflowLogViewModel = hiltViewModel(),
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val state by vm.state.collectAsStateWithLifecycle()
    val expandedSteps by vm.expandedSteps.collectAsStateWithLifecycle()

    LaunchedEffect(jobId) { vm.load(jobId) }

    val parsed = state.parsed
    val job = state.jobs.firstOrNull { it.id == state.jobId } ?: state.jobs.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(pal.canvas).navigationBarsPadding(),
        contentPadding = PaddingValues(bottom = look.metrics.bottomInset),
    ) {
        item(key = "cwl_masthead") {
            CuratedWorkflowMasthead(
                look = look,
                eyebrow = "$owner/$repo · run #$runId",
                onBack = onBack,
                lead = if (jewel) "Log " else (job?.name ?: "Log"),
                payload = if (jewel) "#$jobId" else null,
            )
        }
        item(key = "cwl_job") {
            if (job != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin).padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CuratedWorkflowStatusPill(look, status = job.status, conclusion = job.conclusion)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        job.name.ifBlank { "job $jobId" },
                        style = TextStyle(
                            fontFamily = if (jewel) com.pockethub.ui.theme.PlayfairFamily else LexendFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = pal.ink,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        when {
            state.loading && parsed == null -> item(key = "cwl_loading") { CuratedWorkflowSpinner(pal.ink) }
            state.error != null && parsed == null -> item(key = "cwl_error") {
                Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin)) {
                    Text(state.error ?: "", style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary))
                }
            }
            parsed != null -> {
                parsed.sections.forEach { section ->
                    val expanded = section.number in expandedSteps
                    item(key = "cwl_sec-${section.number}") {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = look.metrics.margin)
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(look.shape.plate))
                                .background(pal.plate)
                                .clickable { vm.toggleStep(section.number) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CuratedWorkflowStatusPill(look, status = section.status, conclusion = section.conclusion)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    section.name.ifBlank { "Step ${section.number}" },
                                    style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.ink),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    if (expanded) {
                        items(section.endLine - section.startLine, key = { "cwl_line-${section.number}-$it" }) { offset ->
                            val line = section.startLine + offset
                            Text(
                                text = parsed.lines.getOrNull(line).orEmpty().ifBlank { " " },
                                style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, lineHeight = 16.sp, color = pal.secondary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = look.metrics.margin + 4.dp)
                                    .padding(vertical = 0.5.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Step / job conclusion → dot color, reusing the theme's semantic palette. */
@androidx.compose.runtime.Composable
private fun curatedWorkflowStepColor(conclusion: String?): Color {
    val sem = semanticColors()
    return when (conclusion) {
        "success" -> sem.success
        "failure", "timed_out", "startup_failure" -> sem.danger
        "cancelled" -> sem.neutral
        "skipped" -> sem.neutral
        "in_progress", "queued", "waiting" -> sem.running
        else -> sem.neutral
    }
}

/** "branch / event" label pair, styled like the legacy InfoPill. */
@androidx.compose.runtime.Composable
private fun CuratedWorkflowMetaPill(look: StyleLook, label: String, value: String) {
    val pal = look.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        MonoLabel("$label:", pal.tertiary, size = 10)
        Spacer(Modifier.width(4.dp))
        Text(
            value,
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = pal.ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Locale-aware short date+time for a run's created_at ISO string. */
@androidx.compose.runtime.Composable
private fun curatedWorkflowDateTime(iso: String): String? {
    val millis = remember(iso) {
        runCatching { java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
    } ?: return null
    val fmt = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT) }
    return fmt.format(java.util.Date(millis))
}

/** Plain (non-composable) helper: open an external URL in the browser. */
private fun openUrl(ctx: android.content.Context, url: String?) {
    if (url.isNullOrBlank()) return
    runCatching {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)))
    }
}
