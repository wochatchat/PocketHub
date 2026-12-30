package com.pockethub.ui.curated

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Merge
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.pockethub.data.model.GitHubNotification
import com.pockethub.data.model.NotificationReason
import com.pockethub.ui.components.ErrorState
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.components.RefreshContainer
import com.pockethub.ui.notifications.NotifTab
import com.pockethub.ui.notifications.NotificationsViewModel
import com.pockethub.ui.notifications.ReasonFilter
import com.pockethub.ui.theme.CornerBlob
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import com.pockethub.ui.theme.jewelAt
import com.pockethub.ui.theme.blobAt

/**
 * Curated notifications screen (redesign v2) — same [NotificationsViewModel],
 * same tab/reason semantics; only the chrome, the reason chips and the
 * per-repo groups are restyled.
 *
 * Ink & Stone: black "Inbox" display with a slate underline, a black capsule
 * tab strip, white reason chips (selected inverts), and on paper canvas one
 * white plate per unread row — read rows sit bare with a hairline between.
 * Jewel Serif Night: serif headline ("Your *inbox*"), one white capsule tab
 * strip, jewel-tinted reason chips, and jewel tiles (hue per row) with a
 * corner blob marking the notification kind.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CuratedNotificationsScreen(
    look: StyleLook,
    vm: NotificationsViewModel,
    onNavigateToRepo: (String, String) -> Unit,
    onNavigateToIssue: (String, String, Int) -> Unit,
    onNavigateToPR: (String, String, Int) -> Unit,
    onBack: () -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val guest = LocalGuestMode.current

    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val isLoading by vm.isLoading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val actionMessage by vm.actionMessage.collectAsStateWithLifecycle()
    val tab by vm.currentTab.collectAsStateWithLifecycle()
    val reasonFilter by vm.reasonFilter.collectAsStateWithLifecycle()
    var pendingUnsub by remember { mutableStateOf<GitHubNotification?>(null) }
    var banner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(vm, tab) { vm.loadIfNeeded() }
    LaunchedEffect(actionMessage) {
        actionMessage?.let { msg ->
            banner = msg
            vm.clearActionMessage()
        }
    }

    val grouped = remember(notifications, reasonFilter) {
        val filtered = if (reasonFilter.apiValue == null) notifications
        else notifications.filter { it.reason == reasonFilter.apiValue }
        filtered.groupBy { it.repository?.fullName ?: "unknown" }
    }
    val unreadCount = remember(notifications) { notifications.count { it.unread } }

    Box(Modifier.fillMaxSize().background(pal.canvas).navigationBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // ── Masthead ────────────────────────────────────────────────────
            Column(Modifier.statusBarsPadding().padding(horizontal = look.metrics.margin)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CuratedNotifCircleButton(look, Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.action_back)) {
                        Haptics.tick(view); onBack()
                    }
                    Spacer(Modifier.weight(1f))
                    Eyebrow(if (jewel) "showroom · inbox" else "field notes · inbox", pal.secondary)
                }
                Spacer(Modifier.height(if (jewel) 14.dp else 12.dp))
                if (jewel) {
                    JewelHeadline(
                        lead = stringResource(R.string.curated_notif_inbox_lead),
                        payload = stringResource(R.string.tab_notifications),
                        payloadColor = pal.jewels[1],
                        color = pal.ink,
                        size = 28,
                        maxLines = 2,
                    )
                } else {
                    InkDisplay(
                        text = stringResource(R.string.tab_notifications),
                        color = pal.ink,
                        size = 32,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.width(64.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(InkBlue))
                }
                Spacer(Modifier.height(12.dp))
                CuratedNotifTabStrip(
                    look = look,
                    tabs = NotifTab.entries,
                    selected = tab,
                    label = { t ->
                        when (t) {
                            NotifTab.UNREAD -> stringResource(R.string.tab_unread)
                            NotifTab.PARTICIPATING -> stringResource(R.string.tab_participating)
                            NotifTab.ALL -> stringResource(R.string.tab_all)
                        }
                    },
                    onPick = { Haptics.tick(view); vm.switchTab(it) },
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (unreadCount > 0) {
                        MonoLabel(
                            text = unreadCount.toString().padStart(2, '0'),
                            color = if (jewel) pal.jewels[0] else pal.ink,
                            size = 11,
                        )
                        Spacer(Modifier.width(6.dp))
                        Eyebrow(stringResource(R.string.notifications_unread_eyebrow), pal.tertiary)
                    } else {
                        Eyebrow(stringResource(R.string.notifications_caught_up), pal.tertiary)
                    }
                    Spacer(Modifier.weight(1f))
                    if (tab == NotifTab.UNREAD && notifications.isNotEmpty()) {
                        CuratedNotifTextAction(
                            label = stringResource(R.string.action_mark_all_read),
                            tint = if (jewel) pal.jewels[0] else InkBlue,
                            onClick = { Haptics.tick(view); vm.markAllRead() },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            // ── Reason chips (horizontal) ───────────────────────────────────
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = look.metrics.margin, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReasonFilter.entries.forEach { f ->
                    CuratedNotifChip(
                        look = look,
                        label = stringResource(reasonFilterLabel(f)),
                        selected = reasonFilter == f,
                        onClick = { Haptics.tick(view); vm.switchReasonFilter(f) },
                    )
                }
            }

            banner?.let { msg ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 6.dp)
                        .clip(RoundedCornerShape(look.shape.pill))
                        .background(pal.inverted)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = msg,
                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.onInverted),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_dismiss),
                        style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.onInvertedSecondary),
                        modifier = Modifier.clip(RoundedCornerShape(look.shape.pill)).clickable { banner = null }.padding(4.dp),
                    )
                }
            }

            when {
                isLoading && notifications.isEmpty() -> {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            color = if (jewel) pal.jewels[0] else pal.inverted,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                error != null && notifications.isEmpty() -> {
                    Box(Modifier.fillMaxWidth().padding(top = 40.dp)) {
                        ErrorState(message = error!!, onRetry = { vm.refresh() })
                    }
                }
                notifications.isEmpty() -> {
                    CuratedNotifEmpty(look, stringResource(R.string.no_notifications))
                }
                else -> {
                    RefreshContainer(
                        isRefreshing = isLoading,
                        onRefresh = { vm.refresh() },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyColumn(Modifier.fillMaxSize()) {
                            val entries = grouped.entries.toList()
                            var rowIndex = 0
                            entries.forEach { (repoFullName, list) ->
                                item(key = "cn_h_$repoFullName") {
                                    CuratedNotifRepoHeader(
                                        look = look,
                                        repoFullName = repoFullName,
                                        avatarUrl = list.firstOrNull { it.repository?.owner?.avatarUrl != null }?.repository?.owner?.avatarUrl,
                                        onClick = {
                                            val owner = repoFullName.substringBefore('/')
                                            val repo = repoFullName.substringAfter('/')
                                            onNavigateToRepo(owner, repo)
                                        },
                                    )
                                }
                                itemsIndexed(list, key = { _, n -> "cn_${n.id}" }) { _, notif ->
                                    val index = rowIndex++
                                    CuratedNotifRow(
                                        look = look,
                                        notif = notif,
                                        index = index,
                                        guest = guest,
                                        onMarkRead = { vm.markRead(notif.id) },
                                        onUnsubscribe = { pendingUnsub = notif },
                                        onClick = {
                                            val owner = repoFullName.substringBefore('/')
                                            val repo = repoFullName.substringAfter('/')
                                            val number = notif.subject.url?.substringAfterLast('/')?.toIntOrNull()
                                            when {
                                                number != null && notif.subject.type == "Issue" -> onNavigateToIssue(owner, repo, number)
                                                number != null && notif.subject.type == "PullRequest" -> onNavigateToPR(owner, repo, number)
                                                else -> onNavigateToRepo(owner, repo)
                                            }
                                            if (notif.unread) vm.markRead(notif.id)
                                        },
                                    )
                                }
                            }
                            if (error != null) {
                                item(key = "cn_error_banner") {
                                    Text(
                                        text = error!!,
                                        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = Color(0xFFD14343)),
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 8.dp),
                                    )
                                }
                            }
                            item(key = "cn_footer_gap") { Spacer(Modifier.height(28.dp)) }
                        }
                    }
                }
            }
        }
    }

    // Unsubscribe confirmation — destructive action, ask before firing.
    pendingUnsub?.let { target ->
        CuratedSheet(look = look, onDismiss = { pendingUnsub = null }) {
            CuratedSheetTitle(look, stringResource(R.string.notif_unsub_confirm_title))
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.notif_unsub_confirm_message),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 18.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_cancel),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { pendingUnsub = null },
                )
                CuratedSheetButton(
                    look = look,
                    label = stringResource(R.string.action_unsubscribe),
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val id = target.id
                        pendingUnsub = null
                        vm.unsubscribe(id)
                    },
                )
            }
        }
    }
}

private val InkBlue = Color(0xFF2563EB)

// ── Masthead pieces ───────────────────────────────────────────────────────────

@Composable
private fun CuratedNotifCircleButton(
    look: StyleLook,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        (if (jewel) Modifier.border(1.dp, pal.rule, CircleShape) else Modifier)
            .size(38.dp)
            .clip(CircleShape)
            .background(if (jewel) Color.Transparent else pal.well)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = pal.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CuratedNotifTabStrip(
    look: StyleLook,
    tabs: List<NotifTab>,
    selected: NotifTab,
    label: @Composable (NotifTab) -> String,
    onPick: (NotifTab) -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val stripShape = RoundedCornerShape(look.shape.pill)
    Row(
        Modifier.fillMaxWidth().background(pal.inverted, stripShape).padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { t ->
            val isSelected = t == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(stripShape)
                    .background(if (isSelected) pal.onInverted else Color.Transparent)
                    .clickable { onPick(t) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(t),
                    style = TextStyle(
                        fontFamily = LexendFamily,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = if (isSelected) pal.inverted else pal.onInvertedSecondary,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CuratedNotifChip(
    look: StyleLook,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.pill)
    val bg = when {
        selected && jewel -> pal.jewels[0]
        selected -> pal.inverted
        jewel -> pal.plate
        else -> Color.White
    }
    val fg = when {
        selected && jewel -> Color.Black
        selected -> pal.onInverted
        else -> pal.secondary
    }
    Box(
        Modifier
            .clip(shape)
            .background(bg)
            .then(if (!selected && !jewel) Modifier.border(1.dp, pal.rule, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = LexendFamily,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontSize = 12.sp,
                color = fg,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun CuratedNotifTextAction(label: String, tint: Color, onClick: () -> Unit) {
    Text(
        label,
        style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tint),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

// ── Group header / rows ───────────────────────────────────────────────────────

@Composable
private fun CuratedNotifRepoHeader(
    look: StyleLook,
    repoFullName: String,
    avatarUrl: String?,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = look.metrics.margin, vertical = 6.dp)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (jewel) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(pal.jewels[0]))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = repoFullName,
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                fontWeight = if (jewel) FontWeight.Medium else FontWeight.SemiBold,
                fontSize = if (jewel) 15.sp else 11.sp,
                letterSpacing = if (jewel) 0.sp else 0.8.sp,
                color = if (jewel) pal.ink else pal.secondary,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.weight(1f))
        if (avatarUrl != null) {
            com.pockethub.ui.components.PhAsyncImage(
                model = avatarUrl,
                contentDescription = null,
                modifier = Modifier.size(16.dp).clip(CircleShape),
            )
        }
    }
}

@Composable
private fun CuratedNotifRow(
    look: StyleLook,
    notif: GitHubNotification,
    index: Int,
    guest: Boolean,
    onMarkRead: () -> Unit,
    onUnsubscribe: () -> Unit,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val view = LocalView.current
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val shape = RoundedCornerShape(look.shape.tile)
    val icon = when (notif.subject.type) {
        "PullRequest" -> Icons.Outlined.Merge
        "Release" -> Icons.Outlined.NewReleases
        "Issue" -> Icons.Outlined.Email
        else -> Icons.Outlined.Notifications
    }
    val reasonText = if (notif.reason.isNotBlank() && notif.reason != "subscribed") reasonLabel(notif.reason) else ""
    val ago = curatedAgo(notif.updatedAt)

    if (jewel) {
        val hue = pal.jewelAt(index)
        Box(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 4.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        if (notif.unread) hue.copy(alpha = 0.20f) else pal.plate,
                        shape,
                    )
                    .clip(shape)
                    .clickable { Haptics.tick(view); onClick() }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                NotifRowCore(
                    look = look,
                    jewel = true,
                    notif = notif,
                    icon = icon,
                    reasonText = reasonText,
                    ago = ago,
                    hue = hue,
                    guest = guest,
                    onMarkRead = onMarkRead,
                    onUnsubscribe = onUnsubscribe,
                )
            }
            if (look.blobs.isNotEmpty()) {
                CornerBlob(
                    style = look.blobAt(index),
                    size = 16.dp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 10.dp),
                )
            }
        }
    } else {
        val plate = notif.unread
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = look.metrics.margin, vertical = 3.dp)
                .then(if (plate) Modifier.background(Color.White, shape) else Modifier)
                .clip(shape)
                .clickable { Haptics.tick(view); onClick() }
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            NotifRowCore(
                look = look,
                jewel = false,
                notif = notif,
                icon = icon,
                reasonText = reasonText,
                ago = ago,
                hue = pal.inverted,
                guest = guest,
                onMarkRead = onMarkRead,
                onUnsubscribe = onUnsubscribe,
            )
            if (!plate) {
                Spacer(Modifier.height(10.dp))
                com.pockethub.ui.theme.Hairline(Modifier.fillMaxWidth(), pal.rule)
            }
        }
    }
}

@Composable
private fun NotifRowCore(
    look: StyleLook,
    jewel: Boolean,
    notif: GitHubNotification,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    reasonText: String,
    ago: String,
    hue: Color,
    guest: Boolean,
    onMarkRead: () -> Unit,
    onUnsubscribe: () -> Unit,
) {
    val pal = look.palette
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            // Leading mark: Ink shows a black disc glyph when unread, a hairline
            // ring when read. Jewel draws the glyph on a flat jewel plate.
            if (jewel) {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(hue.copy(alpha = if (notif.unread) 0.34f else 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = notif.subject.type, tint = if (notif.unread) pal.ink else pal.secondary, modifier = Modifier.size(15.dp))
                }
            } else if (notif.unread) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(pal.inverted),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = notif.subject.type, tint = pal.onInverted, modifier = Modifier.size(14.dp))
                }
            } else {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).border(1.dp, pal.rule, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = notif.subject.type, tint = pal.tertiary, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = notif.subject.title,
                    style = TextStyle(
                        fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                        fontStyle = if (jewel) FontStyle.Normal else FontStyle.Normal,
                        fontWeight = if (notif.unread) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = if (jewel) 15.sp else 14.sp,
                        lineHeight = if (jewel) 21.sp else 19.sp,
                        color = if (notif.unread) pal.ink else pal.secondary,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (reasonText.isNotEmpty()) {
                        if (jewel) {
                            Text(
                                text = reasonText,
                                style = TextStyle(
                                    fontFamily = LexendFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp,
                                    color = Color.Black,
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (notif.unread) hue else pal.well)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                maxLines = 1,
                            )
                        } else {
                            Text(
                                text = reasonText,
                                style = TextStyle(
                                    fontFamily = LexendFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp,
                                    color = if (notif.unread) pal.ink else pal.secondary,
                                ),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (ago.isNotEmpty()) MonoLabel(ago, pal.tertiary, size = 10)
                }
            }
            if (notif.unread && !jewel) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.padding(top = 6.dp).size(6.dp).clip(CircleShape).background(pal.inverted))
            }
        }
        if (!guest) {
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().padding(start = if (jewel) 42.dp else 40.dp), verticalAlignment = Alignment.CenterVertically) {
                if (notif.unread) {
                    CuratedNotifTextAction(
                        label = stringResource(R.string.action_mark_read),
                        tint = if (jewel) pal.jewels[0] else InkBlue,
                        onClick = { onMarkRead() },
                    )
                }
                CuratedNotifTextAction(
                    label = stringResource(R.string.action_unsubscribe),
                    tint = pal.secondary,
                    onClick = { onUnsubscribe() },
                )
            }
        }
    }
}

// ── Empty ─────────────────────────────────────────────────────────────────────

@Composable
private fun CuratedNotifEmpty(look: StyleLook, message: String) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(
        Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(52.dp).clip(CircleShape).background(if (jewel) pal.plate else pal.well),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Notifications, null, tint = pal.secondary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
            style = TextStyle(
                fontFamily = if (jewel) PlayfairFamily else LexendFamily,
                fontStyle = if (jewel) FontStyle.Italic else FontStyle.Normal,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = pal.secondary,
            ),
        )
    }
}

// ── Labels ────────────────────────────────────────────────────────────────────

private fun reasonFilterLabel(f: ReasonFilter): Int = when (f) {
    ReasonFilter.ALL -> R.string.notif_reason_all
    ReasonFilter.ASSIGN -> R.string.notif_reason_assign
    ReasonFilter.MENTION -> R.string.notif_reason_mention
    ReasonFilter.REVIEW_REQUESTED -> R.string.notif_reason_review_requested
    ReasonFilter.AUTHOR -> R.string.notif_reason_author
    ReasonFilter.STATE_CHANGE -> R.string.notif_reason_state_change
    ReasonFilter.CI_ACTIVITY -> R.string.notif_reason_ci_activity
}

@Composable
private fun reasonLabel(apiValue: String): String {
    val r = NotificationReason.fromApi(apiValue)
    val resId = when (r) {
        NotificationReason.ASSIGN -> R.string.notif_reason_assign
        NotificationReason.AUTHOR -> R.string.notif_reason_author
        NotificationReason.COMMENT -> R.string.notif_reason_comment
        NotificationReason.CI_ACTIVITY -> R.string.notif_reason_ci_activity
        NotificationReason.MENTION -> R.string.notif_reason_mention
        NotificationReason.REVIEW_REQUESTED -> R.string.notif_reason_review_requested
        NotificationReason.STATE_CHANGE -> R.string.notif_reason_state_change
        NotificationReason.TEAM_MENTION -> R.string.notif_reason_team_mention
        NotificationReason.MANUAL -> R.string.notif_reason_manual
        NotificationReason.SUBSCRIBED -> R.string.notif_reason_subscribed
        NotificationReason.UNKNOWN -> return apiValue
    }
    return stringResource(resId)
}
