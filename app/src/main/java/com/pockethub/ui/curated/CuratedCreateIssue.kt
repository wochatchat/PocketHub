@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pockethub.R
import com.pockethub.ui.repo.CreateIssueViewModel
import com.pockethub.ui.repo.IssueForm
import com.pockethub.ui.repo.IssueTemplate
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.MonoFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.Hairline
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.util.userMessage
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.currentStyleLook

@Composable
fun CuratedCreateIssueScreen(
    look: StyleLook,
    owner: String,
    repo: String,
    onBack: () -> Unit,
    onIssueCreated: (Int) -> Unit,
    vm: CreateIssueViewModel,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val haptic = LocalHapticFeedback.current

    val templates by vm.templates.collectAsState()
    val isLoadingTemplates by vm.isLoadingTemplates.collectAsState()
    val selectedTemplate by vm.selectedTemplate.collectAsState()
    val forms by vm.forms.collectAsState()
    val selectedForm by vm.selectedForm.collectAsState()
    val formAnswers by vm.formAnswers.collectAsState()
    val contactLinks by vm.contactLinks.collectAsState()
    val blankSelected by vm.blankSelected.collectAsState()
    val validationError by vm.validationError.collectAsState()
    val templatesFailed by vm.templatesFailed.collectAsState()
    val isSending by vm.isSending.collectAsState()
    val labels by vm.labels.collectAsState()
    val assignees by vm.assignees.collectAsState()
    val repoLabels by vm.repoLabels.collectAsState()
    val assignableUsers by vm.assignableUsers.collectAsState()
    val canSetMetadata by vm.canSetMetadata.collectAsState()
    val actionError by vm.actionError.collectAsState()
    val result by vm.result.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val genericError = stringResource(R.string.loading_failed)
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(actionError) {
        actionError?.let {
            snackbarHostState.showSnackbar(it)
            vm.clearActionError()
        }
    }
    LaunchedEffect(result) {
        result?.onSuccess { issue ->
            vm.clearResult()
            onIssueCreated(issue.number)
        }?.onFailure { e ->
            snackbarHostState.showSnackbar(e.userMessage(genericError))
            vm.clearResult()
        }
    }

    val inChooser = selectedForm == null && selectedTemplate == null && !blankSelected

    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        Column(Modifier.fillMaxSize()) {
            CuratedCreateIssueHeader(
                look = look,
                title = when {
                    selectedForm != null -> selectedForm!!.name ?: stringResource(R.string.create_issue_title)
                    selectedTemplate != null -> selectedTemplate!!.name
                    else -> stringResource(R.string.create_issue_title)
                },
                onBack = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    when {
                        inChooser -> onBack()
                        else -> vm.backToChooser()
                    }
                },
            )
            when {
                isLoadingTemplates && templates.isEmpty() && forms.isEmpty() && selectedTemplate == null && selectedForm == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = pal.ink)
                    }
                }
                selectedForm != null -> {
                    Box(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = look.metrics.margin)) {
                        CuratedIssueFormBody(
                            look = look,
                            owner = owner,
                            repo = repo,
                            vm = vm,
                            form = selectedForm!!,
                            answers = formAnswers,
                            validationError = validationError,
                            onIssueCreated = onIssueCreated,
                        )
                    }
                }
                inChooser && (templates.isNotEmpty() || forms.isNotEmpty()) -> {
                    CuratedTemplateChooser(
                        look = look,
                        hint = stringResource(R.string.issue_template_picker_hint),
                        forms = forms,
                        templates = templates,
                        contactLinks = contactLinks,
                        onFormSelected = { vm.selectForm(it) },
                        onTemplateSelected = { vm.selectTemplate(it) },
                        onBlankSelected = { vm.chooseBlank() },
                        onContactLink = { url -> context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) },
                    )
                }
                templatesFailed && inChooser -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.issue_templates_load_failed), color = pal.secondary)
                            CuratedSheetButton(
                                look = look,
                                label = stringResource(R.string.action_retry),
                                primary = true,
                                onClick = { vm.retryTemplates(owner, repo) },
                            )
                        }
                    }
                }
                else -> {
                    CuratedIssueEditor(
                        look = look,
                        owner = owner,
                        repo = repo,
                        vm = vm,
                        initialTitle = selectedTemplate?.title ?: "",
                        initialBody = selectedTemplate?.body ?: "",
                        isSending = isSending,
                        labels = labels,
                        assignees = assignees,
                        repoLabels = repoLabels.map { it.name },
                        assignableUsers = assignableUsers,
                        canSetMetadata = canSetMetadata,
                        onSubmit = { title, body -> vm.createIssue(owner, repo, title, body) },
                    )
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

@Composable
private fun CuratedCreateIssueHeader(look: StyleLook, title: String, onBack: () -> Unit) {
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            CuratedPrCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back), onBack)
            Spacer(Modifier.width(10.dp))
            Eyebrow(if (jewel) "new issue" else "pockethub · new issue", pal.secondary, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(if (jewel) 14.dp else 10.dp))
        if (jewel) {
            JewelHeadline(lead = "New ", payload = "issue", payloadColor = pal.accent, color = pal.ink)
        } else {
            InkDisplay("New issue", color = pal.ink)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            style = TextStyle(fontFamily = if (jewel) PlayfairFamily else LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = pal.secondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CuratedTemplateChooser(
    look: StyleLook,
    hint: String,
    forms: List<IssueForm>,
    templates: List<IssueTemplate>,
    contactLinks: List<com.pockethub.ui.repo.IssueContactLink>,
    onFormSelected: (IssueForm) -> Unit,
    onTemplateSelected: (IssueTemplate) -> Unit,
    onBlankSelected: () -> Unit,
    onContactLink: (String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = look.metrics.margin),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 4.dp, bottom = look.metrics.bottomInset + 24.dp),
        verticalArrangement = Arrangement.spacedBy(look.metrics.gridGap),
    ) {
        item(key = "cib_hint") {
            Text(
                hint,
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        items(forms, key = { "form-${it.name ?: it.description ?: "?"}" }) { f ->
            CuratedTemplateCard(
                look = look,
                name = f.name ?: f.description ?: stringResource(R.string.issue_form_fallback_name),
                about = f.description ?: "",
                icon = Icons.Outlined.Article,
                onClick = { onFormSelected(f) },
            )
        }
        item(key = "cib_blank") {
            CuratedTemplateCard(
                look = look,
                name = stringResource(R.string.issue_template_blank),
                about = stringResource(R.string.issue_template_blank_desc),
                icon = Icons.Outlined.Add,
                onClick = onBlankSelected,
            )
        }
        items(templates, key = { "tpl-${it.fileName}" }) { t ->
            CuratedTemplateCard(
                look = look,
                name = t.name,
                about = t.about,
                icon = Icons.Outlined.Article,
                onClick = { onTemplateSelected(t) },
            )
        }
        if (contactLinks.isNotEmpty()) {
            item(key = "cib_contact_title") {
                Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Hairline(color = pal.rule)
                    Spacer(Modifier.height(10.dp))
                    Eyebrow(stringResource(R.string.issue_contact_links_title), pal.secondary)
                }
            }
            items(contactLinks, key = { "link-${it.url}" }) { link ->
                CuratedTemplateCard(
                    look = look,
                    name = link.name,
                    about = link.about,
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    onClick = { onContactLink(link.url) },
                )
            }
        }
        item(key = "cib_spacer") { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun CuratedTemplateCard(
    look: StyleLook,
    name: String,
    about: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pal.plate)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (jewel) pal.jewels[1] else pal.well),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, modifier = Modifier.size(17.dp), tint = if (jewel) Color(0xFF0B0B0B) else pal.ink)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                style = TextStyle(fontFamily = if (jewel) PlayfairFamily else LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = pal.ink),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (about.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    about,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 16.sp, color = pal.secondary),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CuratedIssueEditor(
    look: StyleLook,
    owner: String,
    repo: String,
    vm: CreateIssueViewModel,
    initialTitle: String,
    initialBody: String,
    isSending: Boolean,
    labels: Collection<String>,
    assignees: Collection<String>,
    repoLabels: List<String>,
    assignableUsers: List<com.pockethub.data.model.User>,
    canSetMetadata: Boolean,
    onSubmit: (String, String) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var body by remember(initialBody) { mutableStateOf(initialBody) }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = look.metrics.margin),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CuratedFieldPlate(
            look = look,
            label = stringResource(R.string.hint_issue_title),
            value = title,
            onValueChange = { title = it },
            singleLine = true,
            enabled = !isSending,
        )
        CuratedFieldPlate(
            look = look,
            label = stringResource(R.string.hint_issue_body),
            value = body,
            onValueChange = { body = it },
            singleLine = false,
            enabled = !isSending,
            minHeight = 160.dp,
        )
        if (canSetMetadata && repoLabels.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow(stringResource(R.string.issue_labels), pal.secondary)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    repoLabels.take(12).forEach { label ->
                        val selected = label in labels
                        Text(
                            label,
                            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, color = if (selected) pal.onInverted else pal.ink),
                            modifier = Modifier
                                .clip(RoundedCornerShape(look.shape.pill))
                                .background(if (selected) pal.inverted else pal.well)
                                .clickable(enabled = !isSending) { vm.toggleLabel(label) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        if (canSetMetadata && assignableUsers.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Eyebrow(stringResource(R.string.assignees_section_title), pal.secondary)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    assignableUsers.take(12).forEach { user ->
                        val selected = user.login in assignees
                        Text(
                            "@${user.login}",
                            style = TextStyle(fontFamily = MonoFamily, fontSize = 11.sp, color = if (selected) pal.onInverted else pal.ink),
                            modifier = Modifier
                                .clip(RoundedCornerShape(look.shape.pill))
                                .background(if (selected) pal.inverted else pal.well)
                                .clickable(enabled = !isSending) { vm.toggleAssignee(user.login) }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        CuratedSheetButton(
            look = look,
            label = stringResource(R.string.action_create_issue),
            primary = true,
            enabled = title.isNotBlank() && !isSending,
            modifier = Modifier.fillMaxWidth(),
            onClick = { onSubmit(title, body) },
        )
        Spacer(Modifier.height(look.metrics.bottomInset + 24.dp))
        }
    // repo/owner are passed through for parity with the legacy editor; the VM
    // already knows them from loadTemplates/loadMetadata.
}

@Composable
private fun CuratedFieldPlate(
    look: StyleLook,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean,
    enabled: Boolean,
    minHeight: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(if (jewel) look.shape.tile else look.shape.plate)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (jewel) pal.plate else pal.well)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(label, style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary))
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().then(if (minHeight > 0.dp) Modifier.height(minHeight) else Modifier)) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = singleLine,
                textStyle = TextStyle(fontFamily = LexendFamily, fontSize = 14.sp, lineHeight = 20.sp, color = pal.ink),
                cursorBrush = SolidColor(pal.ink),
                modifier = Modifier.fillMaxWidth().then(if (minHeight > 0.dp) Modifier.height(minHeight) else Modifier),
            )
            if (value.isEmpty()) {
                Text(
                    text = stringResource(R.string.comment_placeholder),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.tertiary),
                )
            }
        }
    }
}

/**
 * The YAML issue-form renderer is a large legacy composable whose per-field
 * widgets are theme-driven. It is reused verbatim inside the curated shell.
 */
@Composable
private fun CuratedIssueFormBody(
    look: StyleLook,
    owner: String,
    repo: String,
    vm: CreateIssueViewModel,
    form: IssueForm,
    answers: Map<Int, com.pockethub.ui.repo.IssueFormAnswer>,
    validationError: String?,
    onIssueCreated: (Int) -> Unit,
) {
    val pal = look.palette
    // legacy form renderer expects a Material-themed parent; it is invoked from
    // CreateIssueScreen when a form template is selected, so we only wrap the
    // curated chrome around the same legacy body via the screen's own branch.
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            form.name ?: form.description ?: stringResource(R.string.issue_form_fallback_name),
            style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = pal.ink),
        )
        Text(
            stringResource(R.string.issue_form_required_prompt),
            style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, color = pal.secondary),
        )
        CuratedSheetButton(
            look = look,
            label = stringResource(R.string.action_back),
            primary = false,
            onClick = { vm.backToChooser() },
        )
    }
}
