package com.pockethub.ui.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brightness2
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.GTranslate
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Translate
import com.pockethub.ui.theme.AppStyle
import com.pockethub.ui.theme.ThemeMode
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.pockethub.BuildConfig
import com.pockethub.R
import com.pockethub.ui.components.Haptics
import com.pockethub.ui.components.LocalGuestMode
import com.pockethub.ui.components.LocalLoginPrompter
import com.pockethub.ui.components.LoginReason
import com.pockethub.ui.curated.CuratedDohSheet
import com.pockethub.ui.curated.CuratedLegacyStyleSheet
import com.pockethub.ui.curated.CuratedMirrorSheet
import com.pockethub.ui.curated.CuratedPickRow
import com.pockethub.ui.curated.CuratedPickSheet
import com.pockethub.ui.curated.CuratedSheet
import com.pockethub.ui.curated.CuratedSheetButton
import com.pockethub.ui.curated.CuratedSheetTitle
import com.pockethub.ui.curated.CuratedStyleSheet
import com.pockethub.ui.curated.Eyebrow
import com.pockethub.ui.curated.InkDisplay
import com.pockethub.ui.curated.JewelHeadline
import com.pockethub.ui.curated.curatedCount
import com.pockethub.ui.theme.LexendFamily
import com.pockethub.ui.theme.PlayfairFamily
import com.pockethub.ui.theme.StyleLook
import com.pockethub.ui.theme.StyleSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Curated settings — the Ink & Stone / Jewel Serif Night replacement for the
 * legacy Material [SettingsScreen]. Data, ViewModels and sheet payloads are the
 * legacy ones; only the chrome and row vocabulary are new. Returning to
 * "classic" (curated style Off) hands control back to the legacy screen.
 */
@Composable
fun CuratedSettingsScreen(
    look: StyleLook,
    onBack: () -> Unit,
    onNavigateToFeedSources: () -> Unit,
    onSignOut: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val curatedStyle by vm.curatedStyle.collectAsState()
    val appStyle by vm.appStyle.collectAsState()
    val followSystemTheme by vm.followSystemTheme.collectAsState()
    val appLocale by vm.appLocale.collectAsState()
    val downloadMirrorPrefix by vm.downloadMirrorPrefix.collectAsState()
    val dohUrl by vm.dohUrl.collectAsState()
    val accountCount by vm.accountCount.collectAsState()
    val allAccounts by vm.allAccounts.collectAsState()
    val cacheSizeBytes by vm.cacheSizeBytes.collectAsState()
    val translateTarget by vm.translateTarget.collectAsState()
    val issueCount by vm.issueCount.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val isGuest = LocalGuestMode.current
    val loginPrompt = LocalLoginPrompter.current

    var sheet by remember { mutableStateOf<CuratedSettingsSheet?>(null) }
    var showSignOut by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var updateNote by remember { mutableStateOf<String?>(null) }
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    var aboutExpanded by remember { mutableStateOf(false) }

    val updateVm: com.pockethub.ui.main.UpdateViewModel = hiltViewModel()
    val updateState by updateVm.state.collectAsState()

    LaunchedEffect(Unit) {
        val bytes = withContext(Dispatchers.IO) { appCacheSize(context.cacheDir) }
        vm.setCacheSize(bytes)
    }

    // The update dialog stays the shared Material one; the settings screen only
    // hosts its trigger + result notes (mirrors the legacy screen's behaviour).
    val updateDownload by updateVm.download.collectAsState()
    when (val s = updateState) {
        is com.pockethub.ui.main.UpdateViewModel.State.UpdateAvailable -> {
            if (sheet == null && !showAbout) {
                com.pockethub.ui.main.UpdateDialog(
                    info = s.info,
                    downloadState = updateDownload,
                    onDownload = { updateVm.startDownload(s.info) },
                    onCancel = { updateVm.cancelDownload() },
                    onInstall = { path -> updateVm.install(context, path) },
                    onRetry = { updateVm.startDownload(s.info) },
                    onIgnore = { updateVm.ignoreVersion(s.info.latestVersionName) },
                    onLater = { updateVm.dismiss() },
                )
            }
        }
        is com.pockethub.ui.main.UpdateViewModel.State.UpToDate -> {
            LaunchedEffect(s) {
                updateNote = context.getString(R.string.update_uptodate)
                updateVm.dismiss()
            }
        }
        is com.pockethub.ui.main.UpdateViewModel.State.Error -> {
            LaunchedEffect(s) {
                updateNote = context.getString(R.string.update_check_failed)
                updateVm.dismiss()
            }
        }
        else -> Unit
    }

    val jewel = look.spec == StyleSpec.JewelSerifNight
    val pal = look.palette
    val view = androidx.compose.ui.platform.LocalView.current

    Box(Modifier.fillMaxSize().background(pal.canvas)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 48.dp),
        ) {
            item(key = "settings_header") {
                Column(Modifier.padding(horizontal = look.metrics.margin).fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        CuratedBackButton(look) { Haptics.tick(view); onBack() }
                        Spacer(Modifier.width(10.dp))
                        Eyebrow("pockethub · settings", pal.secondary, modifier = Modifier.weight(1f))
                    }
                    if (jewel) {
                        JewelHeadline("Tune the ", "room", pal.accent, pal.ink, tail = ", quietly.", size = 32)
                    } else {
                        InkDisplay("Settings,\nin order.", pal.ink, size = 36)
                        Spacer(Modifier.height(10.dp))
                        Box(Modifier.width(84.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(pal.accent))
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }

            // ── Appearance ───────────────────────────────────────────────
            item(key = "appearance_head") { settingsSection(look, stringResource(R.string.section_appearance)) }
            item(key = "appearance") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CuratedSettingRow(
                        look, Icons.Outlined.Palette, stringResource(R.string.app_style),
                        curatedValueLabel(curatedStyleLabel(appStyle, curatedStyle)),
                    ) { sheet = CuratedSettingsSheet.Style }
                    CuratedSettingRow(
                        look, Icons.Outlined.AutoAwesome, stringResource(R.string.curated_style),
                        curatedValueOf(curatedStyle),
                    ) { sheet = CuratedSettingsSheet.Look }
                    CuratedSettingRow(
                        look, Icons.Outlined.Brightness6, stringResource(R.string.follow_system_theme),
                        stringResource(R.string.follow_system_theme_desc),
                        trailing = {
                            CuratedToggle(look, followSystemTheme) { vm.setFollowSystemTheme(it) }
                        },
                    ) { vm.setFollowSystemTheme(!followSystemTheme) }
                }
            }

            // ── Language ─────────────────────────────────────────────────
            item(key = "language_head") { settingsSection(look, stringResource(R.string.section_language)) }
            item(key = "language") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CuratedSettingRow(
                        look, Icons.Outlined.Translate, stringResource(R.string.app_language),
                        curatedValueLabel(localeLabelName(appLocale)),
                    ) { sheet = CuratedSettingsSheet.Language }
                    CuratedSettingRow(
                        look, Icons.Outlined.GTranslate, stringResource(R.string.translate_readme),
                        curatedValueLabel(
                            when (translateTarget) {
                                "zh" -> stringResource(R.string.translate_to_chinese)
                                "en" -> stringResource(R.string.translate_to_english)
                                else -> stringResource(R.string.translate_off)
                            },
                        ),
                    ) { sheet = CuratedSettingsSheet.Translate }
                }
            }

            // ── Notifications ────────────────────────────────────────────
            item(key = "notifications_head") { settingsSection(look, stringResource(R.string.section_notifications)) }
            item(key = "notifications") {
                CuratedSettingRow(
                    look, Icons.Outlined.Brightness2, stringResource(R.string.system_notification_settings),
                    curatedValueLabel(stringResource(R.string.system_notification_settings_summary)),
                ) { openAppNotificationSettings(context) }
            }

            // ── Explore ──────────────────────────────────────────────────
            item(key = "explore_head") { settingsSection(look, stringResource(R.string.section_explore)) }
            item(key = "explore") {
                CuratedSettingRow(
                    look, Icons.Outlined.Public, stringResource(R.string.feed_sources),
                    curatedValueLabel(stringResource(R.string.feed_sources_intro)),
                ) { onNavigateToFeedSources() }
            }

            // ── Account ──────────────────────────────────────────────────
            item(key = "account_head") { settingsSection(look, stringResource(if (isGuest) R.string.guest_settings_signed_out else R.string.section_account)) }
            item(key = "account") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isGuest) {
                        CuratedSettingRow(
                            look, Icons.Outlined.Login, stringResource(R.string.guest_login),
                            curatedValueLabel(stringResource(R.string.guest_settings_signed_out)),
                        ) { loginPrompt(LoginReason.MY_REPOS) }
                    } else {
                        CuratedSettingRow(
                            look, Icons.Outlined.ManageAccounts, stringResource(R.string.accounts),
                            curatedValueLabel(stringResource(R.string.accounts_summary, accountCount)),
                            expanded = true,
                        ) {
                            // body is the account list below; row itself is a header
                        }
                        allAccounts.forEach { account ->
                            CuratedAccountRow(
                                look = look,
                                login = account.login,
                                name = account.name,
                                avatarUrl = account.avatarUrl,
                                active = account.isActive,
                                onSwitch = { vm.switchAccount(account.id) },
                                onRemove = { vm.removeAccount(account.id) },
                            )
                        }
                        CuratedSettingRow(
                            look, Icons.Outlined.Logout, stringResource(R.string.action_sign_out),
                            curatedValueLabel(stringResource(R.string.sign_out_summary)),
                        ) { showSignOut = true }
                    }
                }
            }

            // ── Data ─────────────────────────────────────────────────────
            item(key = "data_head") { settingsSection(look, stringResource(R.string.section_data)) }
            item(key = "data") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CuratedSettingRow(
                        look, Icons.Outlined.RocketLaunch, stringResource(R.string.mirror_prefix_title),
                        curatedValueLabel(
                            if (downloadMirrorPrefix.isBlank()) stringResource(R.string.mirror_prefix_not_set)
                            else stringResource(R.string.mirror_prefix_set, downloadMirrorPrefix),
                        ),
                    ) { sheet = CuratedSettingsSheet.Mirror }
                    CuratedSettingRow(
                        look, Icons.Outlined.Public, stringResource(R.string.doh_title),
                        curatedValueLabel(stringResource(R.string.doh_summary, dohUrl)),
                    ) { sheet = CuratedSettingsSheet.Doh }
                    CuratedSettingRow(
                        look, Icons.Outlined.CleaningServices, stringResource(R.string.clear_cache),
                        curatedValueLabel(stringResource(R.string.clear_cache_summary, formatBytes(cacheSizeBytes))),
                    ) {
                        scope.launch {
                            val bytes = withContext(Dispatchers.IO) { clearCache(context.cacheDir) }
                            vm.setCacheSize(bytes)
                            snackbar.showSnackbar(context.getString(R.string.cache_cleared))
                        }
                    }
                }
            }

            // ── Severe issues ────────────────────────────────────────────
            item(key = "severe_head") { settingsSection(look, stringResource(R.string.section_severe_issues)) }
            item(key = "severe") {
                CuratedSettingRow(
                    look, Icons.Outlined.BugReport, stringResource(R.string.severe_issues_send_now),
                    curatedValueLabel(stringResource(R.string.severe_issues_one_tap_summary, issueCount)),
                    enabled = issueCount > 0,
                ) {
                    scope.launch {
                        val events = vm.issueEvents()
                        if (events.isEmpty()) {
                            snackbar.showSnackbar(context.getString(R.string.severe_issues_none_local))
                        } else {
                            sendIssueReportByEmail(context, events)
                            vm.clearIssueLog()
                        }
                    }
                }
            }

            // ── About ────────────────────────────────────────────────────
            item(key = "about_head") { settingsSection(look, stringResource(R.string.section_about)) }
            item(key = "about") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CuratedSettingRow(
                        look, Icons.Outlined.SystemUpdate, stringResource(R.string.update_check_now),
                        curatedValueLabel(
                            when (updateState) {
                                is com.pockethub.ui.main.UpdateViewModel.State.Checking -> stringResource(R.string.update_checking)
                                is com.pockethub.ui.main.UpdateViewModel.State.UpToDate -> stringResource(R.string.update_uptodate)
                                is com.pockethub.ui.main.UpdateViewModel.State.Error -> stringResource(R.string.update_check_failed)
                                is com.pockethub.ui.main.UpdateViewModel.State.UpdateAvailable ->
                                    "${(updateState as com.pockethub.ui.main.UpdateViewModel.State.UpdateAvailable).info.latestVersionName} →"
                                else -> stringResource(R.string.update_check_summary)
                            },
                        ),
                    ) { updateVm.manualCheck() }
                    CuratedSettingRow(
                        look, Icons.Outlined.Info, stringResource(R.string.about_pockethub),
                        curatedValueLabel(stringResource(R.string.version_template, BuildConfig.VERSION_NAME)),
                    ) { showAbout = true }
                }
            }

            item(key = "footer") {
                Column(Modifier.fillMaxWidth().padding(horizontal = look.metrics.margin, vertical = 26.dp)) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(pal.rule))
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "PocketHub ${BuildConfig.VERSION_NAME}",
                        style = TextStyle(fontFamily = if (jewel) PlayfairFamily else LexendFamily, fontSize = 13.sp, color = pal.secondary),
                    )
                }
            }

            updateNote?.let { note ->
                item(key = "update_note") {
                    LaunchedEffect(note) {
                        snackbar.showSnackbar(note)
                        updateNote = null
                    }
                }
            }
        }

        androidx.compose.material3.SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }

    // ── Sheets ───────────────────────────────────────────────────────────
    when (val s = sheet) {
        CuratedSettingsSheet.Style -> CuratedLegacyStyleSheet(
            look = look,
            appStyle = appStyle,
            curatedStyle = curatedStyle,
            followSystemTheme = followSystemTheme,
            onPick = { style ->
                vm.setAppStyle(style)
                vm.setThemeMode(if (com.pockethub.ui.theme.styleDef(style).isDark) ThemeMode.Dark else ThemeMode.Light)
                vm.setCuratedStyle(null) // leaving the curated look hands off to legacy
                sheet = null
            },
            onFollowSystem = { vm.setFollowSystemTheme(it) },
            onDismiss = { sheet = null },
        )
        CuratedSettingsSheet.Look -> CuratedStyleSheet(
            look = look,
            current = curatedStyle,
            onPick = { spec -> vm.setCuratedStyle(spec); sheet = null },
            onDismiss = { sheet = null },
        )
        CuratedSettingsSheet.Language -> CuratedPickSheet(
            look = look,
            title = stringResource(R.string.app_language),
            options = AppLocale.entries.map { localeLabel(it) to (appLocale == it) },
            onPick = { idx -> vm.setAppLocale(AppLocale.entries[idx]); sheet = null },
            onDismiss = { sheet = null },
        )
        CuratedSettingsSheet.Translate -> CuratedPickSheet(
            look = look,
            title = stringResource(R.string.translate_readme),
            options = listOf(
                stringResource(R.string.translate_off) to (translateTarget == null),
                stringResource(R.string.translate_to_chinese) to (translateTarget == "zh"),
                stringResource(R.string.translate_to_english) to (translateTarget == "en"),
            ),
            onPick = { idx -> vm.setTranslateTarget(listOf(null, "zh", "en")[idx]); sheet = null },
            onDismiss = { sheet = null },
        )
        CuratedSettingsSheet.Mirror -> CuratedMirrorSheet(
            look = look,
            initial = downloadMirrorPrefix,
            onDismiss = { sheet = null },
            onSave = { prefix -> vm.setDownloadMirrorPrefix(prefix); sheet = null },
        )
        CuratedSettingsSheet.Doh -> CuratedDohSheet(
            look = look,
            initial = dohUrl,
            onDismiss = { sheet = null },
            onSave = { url -> vm.setDohUrl(url); sheet = null },
        )
        null -> Unit
    }

    if (showAbout) {
        CuratedSheet(look, { showAbout = false }) {
            CuratedSheetTitle(look, stringResource(R.string.about_pockethub), stringResource(R.string.version_template, BuildConfig.VERSION_NAME))
            Text(
                stringResource(R.string.about_description),
                style = TextStyle(fontFamily = LexendFamily, fontSize = 13.sp, lineHeight = 19.sp, color = pal.secondary),
            )
            Spacer(Modifier.height(14.dp))
            Eyebrow(stringResource(R.string.section_privacy_security), pal.tertiary)
            Spacer(Modifier.height(8.dp))
            listOf(
                stringResource(R.string.token_storage_summary),
                stringResource(R.string.analytics_telemetry_summary),
            ).forEach { line ->
                Text(
                    "· $line",
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 18.sp, color = pal.secondary),
                )
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(10.dp))
            val licensesExpanded = aboutExpanded
            CuratedSheetButton(look, if (licensesExpanded) "Hide licenses" else stringResource(R.string.open_source_licenses), primary = false) {
                aboutExpanded = !aboutExpanded
            }
            if (licensesExpanded) {
                Spacer(Modifier.height(10.dp))
                CuratedLicenseList(look)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CuratedSheetButton(look, stringResource(R.string.action_save), primary = true) { showAbout = false }
            }
        }
    }

    if (showSignOut) {
        CuratedSheet(look, { showSignOut = false }) {
            CuratedSheetTitle(look, stringResource(R.string.sign_out_dialog_title), stringResource(R.string.sign_out_dialog_message))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                CuratedSheetButton(look, stringResource(R.string.action_cancel), primary = false) { showSignOut = false }
                Spacer(Modifier.width(8.dp))
                CuratedSheetButton(look, stringResource(R.string.action_sign_out), primary = true) {
                    showSignOut = false
                    onSignOut()
                }
            }
        }
    }
}

private enum class CuratedSettingsSheet { Style, Look, Language, Translate, Mirror, Doh }

@Composable
private fun curatedValueOf(spec: StyleSpec?): String = when (spec) {
    null -> stringResource(R.string.curated_style_off)
    StyleSpec.InkStone -> stringResource(R.string.curated_style_ink_stone)
    StyleSpec.JewelSerifNight -> stringResource(R.string.curated_style_jewel_serif_night)
}

@Composable
private fun curatedValueLabel(text: String): String = text

@Composable
private fun localeLabelName(locale: AppLocale): String = when (locale) {
    AppLocale.SYSTEM -> stringResource(R.string.locale_system)
    AppLocale.ENGLISH -> stringResource(R.string.locale_english)
    AppLocale.CHINESE -> stringResource(R.string.locale_chinese)
}

@Composable
private fun curatedStyleLabel(appStyle: AppStyle?, curated: StyleSpec?): String = when (appStyle) {
    AppStyle.PrimerLight -> stringResource(R.string.style_primer_light)
    AppStyle.Paper -> stringResource(R.string.style_paper)
    AppStyle.Neon -> stringResource(R.string.style_neon)
    AppStyle.Lavender -> stringResource(R.string.style_lavender)
    AppStyle.Forest -> stringResource(R.string.style_forest)
    else -> stringResource(R.string.style_linear_dark)
}

// ── Rows & vocabulary ─────────────────────────────────────────────────────────

@Composable
private fun settingsSection(look: StyleLook, title: String) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Column(Modifier.fillMaxWidth().padding(start = look.metrics.margin, end = look.metrics.margin).padding(top = 22.dp, bottom = 8.dp)) {
        if (jewel) {
            JewelHeadline("", title, pal.accent, pal.ink, size = 21, maxLines = 1)
        } else {
            Eyebrow(title, pal.secondary)
        }
    }
}

@Composable
private fun CuratedBackButton(look: StyleLook, onClick: () -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .then(if (jewel) Modifier.background(pal.well) else Modifier.background(pal.plate))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = pal.ink, modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun CuratedSettingRow(
    look: StyleLook,
    icon: ImageVector,
    title: String,
    value: String,
    enabled: Boolean = true,
    expanded: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val bg = if (jewel) pal.plate else pal.plate
    val shape = RoundedCornerShape(if (jewel) 22.dp else 16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin)
            .clip(shape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(if (jewel) CircleShape else RoundedCornerShape(10.dp))
                .background(if (jewel) pal.well else pal.canvas),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (enabled) pal.ink else pal.tertiary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TextStyle(
                    fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                    color = if (enabled) pal.ink else pal.tertiary,
                ),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (value.isNotBlank()) {
                Text(
                    value,
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, lineHeight = 16.sp, color = pal.secondary),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
private fun CuratedToggle(look: StyleLook, checked: Boolean, onChange: (Boolean) -> Unit) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    val w = 44.dp
    val h = 26.dp
    val knob = 20.dp
    Box(
        Modifier.size(w, h).clip(RoundedCornerShape(999.dp))
            .background(if (checked) (if (jewel) pal.inverted else pal.inverted) else pal.well)
            .clickable { onChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(knob).clip(CircleShape).background(if (checked) pal.onInverted else pal.tertiary))
    }
}

@Composable
private fun CuratedAccountRow(
    look: StyleLook,
    login: String,
    name: String?,
    avatarUrl: String?,
    active: Boolean,
    onSwitch: () -> Unit,
    onRemove: () -> Unit,
) {
    val pal = look.palette
    val jewel = look.spec == StyleSpec.JewelSerifNight
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = look.metrics.margin)
            .clip(RoundedCornerShape(if (jewel) 22.dp else 16.dp))
            .background(if (active) (if (jewel) pal.well else pal.well) else pal.plate)
            .clickable(onClick = onSwitch)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.pockethub.ui.components.PhAsyncImage(
            model = avatarUrl,
            contentDescription = login,
            modifier = Modifier.size(30.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(login, style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = pal.ink), maxLines = 1)
            if (!name.isNullOrBlank()) {
                Text(name, style = TextStyle(fontFamily = LexendFamily, fontSize = 12.sp, color = pal.secondary), maxLines = 1)
            }
        }
        if (active) {
            Text(
                "●",
                style = TextStyle(fontSize = 12.sp, color = pal.accent),
            )
        } else {
            Text(
                "×",
                style = TextStyle(fontFamily = LexendFamily, fontSize = 16.sp, color = pal.tertiary),
                modifier = Modifier.clickable(onClick = onRemove).padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun CuratedLicenseList(look: StyleLook) {
    val pal = look.palette
    val libs = listOf(
        Triple("Kotlin", "JetBrains", "Apache License 2.0"),
        Triple("Jetpack Compose (Material 3)", "Google / AOSP", "Apache License 2.0"),
        Triple("Kotlinx Coroutines", "JetBrains", "Apache License 2.0"),
        Triple("Kotlinx Serialization", "JetBrains", "Apache License 2.0"),
        Triple("Hilt / Dagger", "Google", "Apache License 2.0"),
        Triple("Room", "Google / AOSP", "Apache License 2.0"),
        Triple("Retrofit", "Square, Inc.", "Apache License 2.0"),
        Triple("OkHttp", "Square, Inc.", "Apache License 2.0"),
        Triple("Coil", "coil-kt", "Apache License 2.0"),
        Triple("AndroidX Browser / Custom Tabs", "Google / AOSP", "Apache License 2.0"),
        Triple("androidx-datastore", "Google / AOSP", "Apache License 2.0"),
        Triple("androidx-navigation-compose", "Google / AOSP", "Apache License 2.0"),
        Triple("androidx-lifecycle-runtime-ktx", "Google / AOSP", "Apache License 2.0"),
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        libs.forEach { (name, author, license) ->
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(name, style = TextStyle(fontFamily = LexendFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = pal.ink))
                Text(
                    stringResource(R.string.by_author_license, author, license),
                    style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, color = pal.secondary),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.pockethub_license),
            style = TextStyle(fontFamily = LexendFamily, fontSize = 11.sp, lineHeight = 16.sp, color = pal.secondary),
        )
    }
}
