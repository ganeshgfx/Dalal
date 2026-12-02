package ganesh.gfx.dalal.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.data.LinkRepository
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.AutoOpenRule
import ganesh.gfx.dalal.domain.model.IncomingLink
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.shizuku.ShizukuManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class DispatcherViewModel(application: Application) : AndroidViewModel(application) {

    private val iconSizePx = (44f * application.resources.displayMetrics.density)
        .roundToInt()
        .coerceAtLeast(1)

    val appRepository = AppRepository(application.packageManager, iconSizePx)
    val linkRepository = LinkRepository(application)
    val preferencesRepository = PreferencesRepository(application)
    val shizukuManager = ShizukuManager(application.packageManager)

    sealed class UiState {
        data object CheckingRule : UiState()
        data class AutoOpening(val app: InstalledApp) : UiState()
        data object Loading : UiState()
        data class AppsFound(val apps: List<InstalledApp>) : UiState()
        data object NoAppsFound : UiState()
        data class Enabling(val app: InstalledApp) : UiState()
        data class LaunchSuccess(val app: InstalledApp) : UiState()
        data class Error(val message: String) : UiState()
    }

    sealed class ShizukuUiState {
        data object Checking : ShizukuUiState()
        data object NotInstalled : ShizukuUiState()
        data object NotRunning : ShizukuUiState()
        data object NoPermission : ShizukuUiState()
        data object Ready : ShizukuUiState()
        data class Error(val message: String) : ShizukuUiState()
    }

    sealed class DisableAppsState {
        data object Idle : DisableAppsState()
        data class Enabling(val appName: String) : DisableAppsState()
        data class Disabling(val current: Int, val total: Int, val appName: String) : DisableAppsState()
        data class Completed(
            val disabledCount: Int,
            val skippedCount: Int,
            val failedCount: Int,
            val errorMessage: String? = null
        ) : DisableAppsState()
    }

    private val _uiState = MutableStateFlow<UiState>(UiState.CheckingRule)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _shizukuUiState = MutableStateFlow<ShizukuUiState>(ShizukuUiState.Checking)
    val shizukuUiState: StateFlow<ShizukuUiState> = _shizukuUiState.asStateFlow()

    private val _disableAppsState = MutableStateFlow<DisableAppsState>(DisableAppsState.Idle)
    val disableAppsState: StateFlow<DisableAppsState> = _disableAppsState.asStateFlow()

    private val _lastLaunchedApp = MutableStateFlow<InstalledApp?>(null)
    val lastLaunchedApp: StateFlow<InstalledApp?> = _lastLaunchedApp.asStateFlow()

    private var currentLink: IncomingLink? = null
    private var searchQuery = MutableStateFlow("")
    val query: StateFlow<String> = searchQuery.asStateFlow()

    // Filtered apps based on search query
    private val _filteredApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val filteredApps: StateFlow<List<InstalledApp>> = _filteredApps.asStateFlow()

    private val _showAllApps = MutableStateFlow(false)
    val showAllApps: StateFlow<Boolean> = _showAllApps.asStateFlow()

    private val syncedDisabledPackages = mutableSetOf<String>()

    init {
        preferencesRepository.attachShizuku(shizukuManager)
        shizukuManager.registerListeners()
        viewModelScope.launch {
            val restored = preferencesRepository.autoRestoreIfEmpty()
            if (restored || shizukuManager.state.value == ShizukuManager.ShizukuState.Ready) {
                syncDisabledAppsToSelection()
            }
        }
        // Monitor Shizuku state
        viewModelScope.launch {
            shizukuManager.state.collect { state ->
                _shizukuUiState.value = when (state) {
                    is ShizukuManager.ShizukuState.NotInstalled -> ShizukuUiState.NotInstalled
                    is ShizukuManager.ShizukuState.NotRunning -> ShizukuUiState.NotRunning
                    is ShizukuManager.ShizukuState.NoPermission -> ShizukuUiState.NoPermission
                    is ShizukuManager.ShizukuState.Ready -> {
                        // Auto-bind service when ready
                        shizukuManager.bindService()
                        viewModelScope.launch {
                            preferencesRepository.autoRestoreIfEmpty()
                            syncDisabledAppsToSelection()
                        }
                        ShizukuUiState.Ready
                    }
                    is ShizukuManager.ShizukuState.Error -> ShizukuUiState.Error(state.message)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        shizukuManager.unregisterListeners()
    }

    fun setIncomingLink(link: IncomingLink) {
        currentLink = link
        _showAllApps.value = false
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.logLink(link.uri.toString())
        }
        discoverApps()
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
        val currentState = _uiState.value
        if (currentState is UiState.AppsFound) {
            _filteredApps.value = if (query.isBlank()) {
                currentState.apps
            } else {
                currentState.apps.filter {
                    it.appName.contains(query, ignoreCase = true) ||
                    it.packageName.contains(query, ignoreCase = true)
                }
            }
        }
    }

    private fun discoverApps() {
        val link = currentLink ?: return
        val includeAll = _showAllApps.value
        val queryMimeType = if (link.originalAction == Intent.ACTION_SEND) null else link.mimeType
        _uiState.value = if (!includeAll) UiState.CheckingRule else UiState.Loading

        viewModelScope.launch {
            if (!includeAll) {
                val rules = preferencesRepository.autoOpenRules.first()
                val matchedRule = AutoOpenRule.findBestMatch(link.uri, rules)
                if (matchedRule != null) {
                    val targetApp = appRepository.findHandlerForPackage(
                        uri = link.uri,
                        mimeType = queryMimeType,
                        packageName = matchedRule.packageName
                    )
                    if (targetApp != null) {
                        selectApp(targetApp, isAutoOpen = true)
                        return@launch
                    }
                }
                _uiState.value = UiState.Loading
            }

            val additionalPackages = preferencesRepository.additionalApps.first()
            val pinnedPackages = preferencesRepository.pinnedApps.first()
            val excludedPackages = preferencesRepository.excludedApps.first()
            val apps = withContext(Dispatchers.IO) {
                appRepository.findHandlers(
                    uri = link.uri,
                    mimeType = queryMimeType,
                    additionalPackages = additionalPackages + pinnedPackages,
                    excludedPackages = excludedPackages,
                    includeAllEnabled = includeAll
                )
            }

            if (apps.isEmpty()) {
                _uiState.value = UiState.NoAppsFound
            } else {
                _uiState.value = UiState.AppsFound(apps)
                _filteredApps.value = apps
            }
        }
    }

    fun showAllSupportedApps() {
        if (_showAllApps.value) return
        _showAllApps.value = true
        discoverApps()
    }

    fun refreshApps() {
        discoverApps()
    }

    fun togglePinnedApp(packageName: String) {
        viewModelScope.launch {
            preferencesRepository.togglePinnedApp(packageName)
        }
    }

    fun selectApp(app: InstalledApp, isAutoOpen: Boolean = false) {
        val link = currentLink
        if (link == null) {
            _uiState.value = UiState.Error("No link to dispatch")
            return
        }

        // Enabled additional apps can be launched directly without Shizuku
        if (app.isEnabled) {
            if (isAutoOpen) {
                _uiState.value = UiState.AutoOpening(app)
                viewModelScope.launch {
                    delay(320L)
                    when (val dispatchResult = linkRepository.dispatchLink(link, app)) {
                        is LinkRepository.DispatchResult.Success -> {
                            _uiState.value = UiState.LaunchSuccess(app)
                        }
                        is LinkRepository.DispatchResult.Failure -> {
                            _uiState.value = UiState.Error(dispatchResult.message)
                        }
                    }
                }
            } else {
                when (val dispatchResult = linkRepository.dispatchLink(link, app)) {
                    is LinkRepository.DispatchResult.Success -> {
                        _uiState.value = UiState.LaunchSuccess(app)
                    }
                    is LinkRepository.DispatchResult.Failure -> {
                        _uiState.value = UiState.Error(dispatchResult.message)
                    }
                }
            }
            return
        }

        // Check Shizuku state (NotRunning may be auto-started below if enabled)
        when (_shizukuUiState.value) {
            is ShizukuUiState.NotInstalled -> {
                _uiState.value = UiState.Error("Shizuku is not installed")
                return
            }
            is ShizukuUiState.NoPermission -> {
                shizukuManager.requestPermission()
                return
            }
            is ShizukuUiState.Error -> {
                _uiState.value = UiState.Error("Shizuku error")
                return
            }
            else -> { /* proceed */ }
        }

        _uiState.value = if (isAutoOpen) UiState.AutoOpening(app) else UiState.Enabling(app)
        val splashStartMs = SystemClock.elapsedRealtime()

        viewModelScope.launch {
            if (_shizukuUiState.value is ShizukuUiState.NotRunning) {
                val preparedState = withContext(Dispatchers.IO) {
                    shizukuManager.prepareForEnable(getApplication(), preferencesRepository)
                }
                when (preparedState) {
                    is ShizukuManager.ShizukuState.NotRunning -> {
                        _uiState.value = UiState.Error("Shizuku is not running")
                        return@launch
                    }
                    is ShizukuManager.ShizukuState.NoPermission -> {
                        shizukuManager.requestPermission()
                        return@launch
                    }
                    is ShizukuManager.ShizukuState.Error -> {
                        _uiState.value = UiState.Error("Shizuku error")
                        return@launch
                    }
                    is ShizukuManager.ShizukuState.NotInstalled -> {
                        _uiState.value = UiState.Error("Shizuku is not installed")
                        return@launch
                    }
                    is ShizukuManager.ShizukuState.Ready -> { /* proceed */ }
                }
            }

            val result = withContext(Dispatchers.IO) {
                shizukuManager.enablePackageAsync(app.packageName)
            }

            if (!result.success) {
                _uiState.value = UiState.Error("Failed to enable ${app.appName}: ${result.message}")
                return@launch
            }

            // Verify enabled
            val isEnabled = withContext(Dispatchers.IO) {
                shizukuManager.isPackageEnabled(app.packageName)
            }

            if (!isEnabled) {
                _uiState.value = UiState.Error("Package enable verification failed for ${app.appName}")
                return@launch
            }

            // Re-resolve activity
            val resolvedComponent = withContext(Dispatchers.IO) {
                appRepository.resolveActivityAfterEnable(link.uri, app.packageName)
            }

            if (isAutoOpen) {
                val remaining = 320L - (SystemClock.elapsedRealtime() - splashStartMs)
                if (remaining > 0) delay(remaining)
            }

            // Dispatch the link
            val dispatchResult = linkRepository.dispatchLink(link, app, resolvedComponent)

            when (dispatchResult) {
                is LinkRepository.DispatchResult.Success -> {
                    withContext(Dispatchers.IO) {
                        shizukuManager.autoStopIfEnabled(getApplication(), preferencesRepository)
                    }
                    _uiState.value = UiState.LaunchSuccess(app)
                }
                is LinkRepository.DispatchResult.Failure -> {
                    _uiState.value = UiState.Error(dispatchResult.message)
                }
            }
        }
    }

    fun refreshShizukuState() {
        shizukuManager.refreshState()
    }

    fun requestShizukuPermission() {
        shizukuManager.requestPermission()
    }

    fun checkShizukuInstalled(): Boolean {
        return shizukuManager.isShizukuInstalled(getApplication<Application>().packageManager)
    }

    fun resolveShizukuPackage(
        preferredPackage: String = "",
        startAction: String = ""
    ): String? {
        return shizukuManager.resolveShizukuPackage(
            getApplication<Application>().packageManager,
            preferredPackage,
            startAction
        )
    }

    fun startShizuku(onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val (token, pkg, action) = withContext(Dispatchers.IO) {
                Triple(
                    preferencesRepository.shizukuAuthToken.first(),
                    preferencesRepository.shizukuPackage.first(),
                    preferencesRepository.shizukuStartAction.first()
                )
            }
            val sent = withContext(Dispatchers.IO) {
                shizukuManager.startShizuku(getApplication(), token, pkg, action)
            }
            onResult(sent)
            if (sent) {
                val deadline = System.currentTimeMillis() + 5000L
                while (System.currentTimeMillis() < deadline) {
                    kotlinx.coroutines.delay(250L)
                    shizukuManager.refreshState()
                    if (_shizukuUiState.value !is ShizukuUiState.NotRunning) break
                }
            }
        }
    }

    fun stopShizuku(onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val (token, pkg, action) = withContext(Dispatchers.IO) {
                Triple(
                    preferencesRepository.shizukuAuthToken.first(),
                    preferencesRepository.shizukuPackage.first(),
                    preferencesRepository.shizukuStopAction.first()
                )
            }
            val sent = withContext(Dispatchers.IO) {
                shizukuManager.stopShizuku(getApplication(), token, pkg, action)
            }
            onResult(sent)
            if (sent) {
                val deadline = System.currentTimeMillis() + 2000L
                while (System.currentTimeMillis() < deadline) {
                    kotlinx.coroutines.delay(200L)
                    shizukuManager.refreshState()
                    if (_shizukuUiState.value is ShizukuUiState.NotRunning) break
                }
            }
        }
    }

    fun clearDisableAppsState() {
        _disableAppsState.value = DisableAppsState.Idle
    }

    fun clearLastLaunchedApp() {
        _lastLaunchedApp.value = null
    }

    fun toggleAppToDisable(packageName: String) {
        viewModelScope.launch {
            preferencesRepository.toggleAppToDisable(packageName)
        }
    }

    private suspend fun syncDisabledAppsToSelection() {
        syncDisabledApps(appRepository.getDisabledPackageNames())
    }

    suspend fun syncDisabledApps(disabledPackages: Set<String>) {
        val toAdd = synchronized(syncedDisabledPackages) {
            val newPackages = disabledPackages - syncedDisabledPackages
            syncedDisabledPackages.addAll(newPackages)
            newPackages
        }
        if (toAdd.isNotEmpty()) {
            preferencesRepository.addAppsToDisable(toAdd)
        }
    }

    private fun isBusyWithManagedApps(): Boolean {
        return _disableAppsState.value is DisableAppsState.Disabling ||
            _disableAppsState.value is DisableAppsState.Enabling
    }

    /**
     * Ensures Shizuku is ready (including auto-start if configured).
     * Returns null when ready, empty string when permission was requested, or error message.
     */
    private suspend fun ensureShizukuReady(): String? {
        when (_shizukuUiState.value) {
            is ShizukuUiState.NotInstalled -> return "Shizuku is not installed"
            is ShizukuUiState.NoPermission -> {
                shizukuManager.requestPermission()
                return ""
            }
            is ShizukuUiState.Error -> return "Shizuku error"
            else -> Unit
        }

        if (_shizukuUiState.value is ShizukuUiState.NotRunning) {
            val preparedState = withContext(Dispatchers.IO) {
                shizukuManager.prepareForEnable(getApplication(), preferencesRepository)
            }
            when (preparedState) {
                is ShizukuManager.ShizukuState.NotRunning -> return "Shizuku is not running"
                is ShizukuManager.ShizukuState.NoPermission -> {
                    shizukuManager.requestPermission()
                    return ""
                }
                is ShizukuManager.ShizukuState.Error -> return "Shizuku error"
                is ShizukuManager.ShizukuState.NotInstalled -> return "Shizuku is not installed"
                is ShizukuManager.ShizukuState.Ready -> Unit
            }
        }
        return null
    }

    fun launchManagedApp(app: InstalledApp) {
        if (isBusyWithManagedApps()) return

        viewModelScope.launch {
            if (!app.isEnabled) {
                val shizukuError = ensureShizukuReady()
                if (shizukuError != null) {
                    if (shizukuError.isNotEmpty()) {
                        _disableAppsState.value = DisableAppsState.Completed(0, 0, 0, shizukuError)
                    }
                    return@launch
                }

                _disableAppsState.value = DisableAppsState.Enabling(app.appName)
                val enableResult = withContext(Dispatchers.IO) {
                    shizukuManager.enablePackageAsync(app.packageName)
                }
                if (!enableResult.success) {
                    _disableAppsState.value = DisableAppsState.Completed(
                        disabledCount = 0,
                        skippedCount = 0,
                        failedCount = 1,
                        errorMessage = "Failed to enable ${app.appName}: ${enableResult.message}"
                    )
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    shizukuManager.autoStopIfEnabled(getApplication(), preferencesRepository)
                }
            }

            val pm = getApplication<Application>().packageManager
            val launchIntent = pm.getLaunchIntentForPackage(app.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

            if (launchIntent == null) {
                _disableAppsState.value = DisableAppsState.Completed(
                    disabledCount = 0,
                    skippedCount = 0,
                    failedCount = 0,
                    errorMessage = "${app.appName} has no launchable activity"
                )
                return@launch
            }

            try {
                getApplication<Application>().startActivity(launchIntent)
                _lastLaunchedApp.value = app.copy(isEnabled = true)
                _disableAppsState.value = DisableAppsState.Idle
            } catch (e: Exception) {
                _disableAppsState.value = DisableAppsState.Completed(
                    disabledCount = 0,
                    skippedCount = 0,
                    failedCount = 0,
                    errorMessage = "Failed to open ${app.appName}: ${e.message}"
                )
            }
        }
    }

    fun disableSingleApp(app: InstalledApp) {
        if (isBusyWithManagedApps()) return

        viewModelScope.launch {
            disablePackages(listOf(app.packageName to app.appName), skippedCount = 0)
        }
    }

    fun disableSelectedApps() {
        if (isBusyWithManagedApps()) return

        viewModelScope.launch {
            val selectedPackages = preferencesRepository.appsToDisable.first()
            if (selectedPackages.isEmpty()) {
                _disableAppsState.value = DisableAppsState.Completed(
                    disabledCount = 0,
                    skippedCount = 0,
                    failedCount = 0,
                    errorMessage = "No apps selected"
                )
                return@launch
            }

            val pm = getApplication<Application>().packageManager
            val toDisable = mutableListOf<Pair<String, String>>()
            var skippedCount = 0

            withContext(Dispatchers.IO) {
                for (pkg in selectedPackages) {
                    if (pkg == "ganesh.gfx.dalal") {
                        skippedCount++
                        continue
                    }
                    val appInfo = try {
                        pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
                    } catch (_: PackageManager.NameNotFoundException) {
                        skippedCount++
                        continue
                    }
                    if (!appInfo.enabled) {
                        skippedCount++
                    } else {
                        val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(pkg)
                        toDisable.add(pkg to label)
                    }
                }
            }

            if (toDisable.isEmpty()) {
                _disableAppsState.value = DisableAppsState.Completed(
                    disabledCount = 0,
                    skippedCount = skippedCount,
                    failedCount = 0
                )
                return@launch
            }

            disablePackages(toDisable, skippedCount)
        }
    }

    private suspend fun disablePackages(
        toDisable: List<Pair<String, String>>,
        skippedCount: Int
    ) {
        val shizukuError = ensureShizukuReady()
        if (shizukuError != null) {
            if (shizukuError.isNotEmpty()) {
                _disableAppsState.value = DisableAppsState.Completed(0, 0, 0, shizukuError)
            }
            return
        }

        var disabledCount = 0
        var failedCount = 0
        var firstError: String? = null
        val disabledPackages = mutableSetOf<String>()

        toDisable.forEachIndexed { index, (pkg, label) ->
            _disableAppsState.value = DisableAppsState.Disabling(
                current = index + 1,
                total = toDisable.size,
                appName = label
            )
            val result = withContext(Dispatchers.IO) {
                shizukuManager.disablePackageAsync(pkg)
            }
            if (result.success) {
                disabledCount++
                disabledPackages.add(pkg)
            } else {
                failedCount++
                if (firstError == null) {
                    firstError = "$label: ${result.message}"
                }
            }
        }

        if (_lastLaunchedApp.value?.packageName in disabledPackages) {
            _lastLaunchedApp.value = null
        }

        withContext(Dispatchers.IO) {
            shizukuManager.autoStopIfEnabled(getApplication(), preferencesRepository)
        }

        _disableAppsState.value = DisableAppsState.Completed(
            disabledCount = disabledCount,
            skippedCount = skippedCount,
            failedCount = failedCount,
            errorMessage = firstError
        )
    }
}
