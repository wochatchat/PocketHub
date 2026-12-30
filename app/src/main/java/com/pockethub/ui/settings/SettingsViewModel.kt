package com.pockethub.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pockethub.data.local.AccountDao
import com.pockethub.data.local.AccountEntity
import com.pockethub.data.remote.NotifScheduler
import com.pockethub.data.remote.SettingsRepository
import com.pockethub.data.reporting.IssueKind
import com.pockethub.data.reporting.IssueReporter
import com.pockethub.data.reporting.IssueReportScheduler
import com.pockethub.ui.theme.AppStyle
import com.pockethub.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val accountDao: AccountDao,
    private val accounts: com.pockethub.data.remote.AccountRepository,
    private val authInterceptor: com.pockethub.data.remote.AuthInterceptor,
    private val notifScheduler: NotifScheduler,
    private val issueReporter: IssueReporter,
    private val issueReportScheduler: IssueReportScheduler,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = settings.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.Dark)

    val appStyle: StateFlow<AppStyle?> = settings.appStyle
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Curated style (redesign v2); null = legacy theme mode applies. */
    val curatedStyle: StateFlow<com.pockethub.ui.theme.StyleSpec?> = settings.curatedStyle
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val followSystemTheme: StateFlow<Boolean> = settings.followSystemTheme
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Stored accounts for the in-settings switcher (sign-in state independent). */
    val allAccounts: StateFlow<List<AccountEntity>> = accounts.allAccounts
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun switchAccount(id: Long) {
        viewModelScope.launch {
            accounts.switchAccount(id)
            authInterceptor.token = accounts.getActiveToken()
        }
    }

    fun removeAccount(id: Long) {
        viewModelScope.launch {
            accounts.removeAccount(id)
            if (accounts.getActiveToken().isBlank()) authInterceptor.token = ""
        }
    }

    fun setFollowSystemTheme(on: Boolean) {
        viewModelScope.launch { settings.setFollowSystemTheme(on) }
    }

    val appLocale: StateFlow<AppLocale> = settings.appLocale
        .map { AppLocale.fromKey(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLocale.SYSTEM)



    /** GitHub file-download accelerator prefix (net branch experiment). */
    val downloadMirrorPrefix: StateFlow<String> = settings.downloadMirrorPrefix
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val dohUrl: StateFlow<String> = settings.dohUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.DEFAULT_DOH_URL)


    val notifPollMinutes: StateFlow<Int> = settings.notifPollMinutes
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val translateTarget: StateFlow<String?> = settings.translateTarget
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Severe-issue reporting
    val issueReportEnabled: StateFlow<Boolean> = settings.issueReportEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val issueReportIntervalDays: StateFlow<Int> = settings.issueReportIntervalDays
        .stateIn(viewModelScope, SharingStarted.Eagerly, 7)

    val issueReportEmail: StateFlow<String> = settings.issueReportEmail
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val issueReportMode: StateFlow<String> = settings.issueReportMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, "email")

    val issueReportTargetRepo: StateFlow<String> = settings.issueReportTargetRepo
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _issueCount = MutableStateFlow(0)
    val issueCount: StateFlow<Int> = _issueCount

    /** Raw events (oldest first): the report screen builds groups from this. */
    private val _issueEvents = MutableStateFlow<List<com.pockethub.data.reporting.IssueEvent>>(emptyList())
    val issueEvents: StateFlow<List<com.pockethub.data.reporting.IssueEvent>> = _issueEvents

    /** Aggregated problem list, newest first (derived from [issueEvents]). */
    val issueGroups: StateFlow<List<com.pockethub.data.reporting.IssueGroup>> = _issueEvents
        .map { com.pockethub.data.reporting.IssueReportAggregator.group(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _issueLoading = MutableStateFlow(false)
    val issueLoading: StateFlow<Boolean> = _issueLoading

    private val _accountCount = MutableStateFlow(0)
    val accountCount: StateFlow<Int> = _accountCount

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes

    init {
        refreshAccountCount()
        refreshIssueCount()
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun setAppStyle(style: AppStyle?) {
        viewModelScope.launch { settings.setAppStyle(style) }
    }

    /** Curated style selector; null returns to the legacy theme mode. */
    fun setCuratedStyle(style: com.pockethub.ui.theme.StyleSpec?) {
        viewModelScope.launch { settings.setCuratedStyle(style) }
    }

    fun setAppLocale(locale: AppLocale) {
        viewModelScope.launch {
            settings.setAppLocale(locale.key)
            val locales = locale.localeTag?.let { LocaleListCompat.create(Locale(it)) }
                ?: LocaleListCompat.getEmptyLocaleList()
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun setDownloadMirrorPrefix(prefix: String) {
        viewModelScope.launch { settings.setDownloadMirrorPrefix(prefix) }
    }

    fun setDohUrl(url: String) {
        viewModelScope.launch { settings.setDohUrl(url) }
    }

    fun setNotifPollMinutes(minutes: Int) {
        viewModelScope.launch {
            settings.setNotifPollMinutes(minutes)
            notifScheduler.schedule(minutes)
        }
    }

    fun setTranslateTarget(target: String?) {
        viewModelScope.launch { settings.setTranslateTarget(target) }
    }

    fun refreshAccountCount() {
        viewModelScope.launch {
            _accountCount.value = accountDao.allAccounts().first().size
        }
    }

    fun setCacheSize(bytes: Long) {
        _cacheSizeBytes.value = bytes
    }

    /**
     * Snapshot the physical count of issues in the ring buffer — used by the
     * Settings screen to say "currently N severe issues collected".
     */
    /**
     * Reload the ring buffer snapshot: count + raw event list (groups are
     * derived). Called on Settings open, after test-stage and after clear.
     */
    fun refreshIssueCount() {
        viewModelScope.launch {
            _issueLoading.value = true
            val events = issueReporter.readLog()
            _issueEvents.value = events
            _issueCount.value = events.size
            _issueLoading.value = false
        }
    }

    /** One-shot read of the local severe-event log for the email report. */
    suspend fun issueEvents(): List<com.pockethub.data.reporting.IssueEvent> = issueReporter.readLog()

    fun setIssueReportEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settings.setIssueReportEnabled(enabled)
            issueReportScheduler.rescheduleFromSettings()
        }
    }

    fun setIssueReportIntervalDays(days: Int) {
        viewModelScope.launch {
            settings.setIssueReportIntervalDays(days)
            issueReportScheduler.rescheduleFromSettings()
        }
    }

    fun setIssueReportEmail(email: String) {
        viewModelScope.launch { settings.setIssueReportEmail(email) }
    }

    fun setIssueReportMode(mode: String) {
        viewModelScope.launch {
            settings.setIssueReportMode(mode)
            issueReportScheduler.rescheduleFromSettings()
        }
    }

    fun setIssueReportTargetRepo(slug: String) {
        viewModelScope.launch { settings.setIssueReportTargetRepo(slug) }
    }

    /**
     * Inject a synthetic test issue into the local ring buffer so the user
     * can verify "Open staged mail" → see the email composer pre-filled end to end.
     */
    fun stageTestIssue(callback: (Boolean) -> Unit) {
        viewModelScope.launch {
            issueReporter.report(
                kind = IssueKind.ERROR,
                subject = "[测试] 这是一条植入的严重问题样本，验证邮件上报链路是否畅通",
                stackTrace = "TestIssue at com.pockethub.ui.settings.SettingsViewModel:stageTestIssue\n" +
                    "  at com.pockethub.data.reporting.IssueReporter.report(IssueReporter.kt)\n" +
                    "  Triggered by user from Settings → Severe-issue reporting",
                extra = listOf("source" to "manual_test").associate { it },
            )
            refreshIssueCount()
            callback(true)
        }
    }

    /** Forget all local events (used after the user manually emails them out). */
    fun clearIssueLog() {
        viewModelScope.launch {
            issueReporter.clearLog()
            refreshIssueCount()
        }
    }
}
