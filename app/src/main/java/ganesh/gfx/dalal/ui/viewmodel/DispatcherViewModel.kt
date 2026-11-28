package ganesh.gfx.dalal.ui.viewmodel

import android.app.Application
import android.content.ComponentName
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

    private val _uiState = MutableStateFlow<UiState>(UiState.CheckingRule)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _shizukuUiState = MutableStateFlow<ShizukuUiState>(ShizukuUiState.Checking)
    val shizukuUiState: StateFlow<ShizukuUiState> = _shizukuUiState.asStateFlow()

    private var currentLink: IncomingLink? = null
    private var searchQuery = MutableStateFlow("")
    val query: StateFlow<String> = searchQuery.asStateFlow()

    // Filtered apps based on search query
    private val _filteredApps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val filteredApps: StateFlow<List<InstalledApp>> = _filteredApps.asStateFlow()

    private val _showAllApps = MutableStateFlow(false)
    val showAllApps: StateFlow<Boolean> = _showAllApps.asStateFlow()

    init {
        preferencesRepository.attachShizuku(shizukuManager)
        shizukuManager.registerListeners()
        viewModelScope.launch {
            preferencesRepository.autoRestoreIfEmpty()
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
        _uiState.value = if (!includeAll) UiState.CheckingRule else UiState.Loading

        viewModelScope.launch {
            if (!includeAll) {
                val rules = preferencesRepository.autoOpenRules.first()
                val matchedRule = AutoOpenRule.findBestMatch(link.uri, rules)
                if (matchedRule != null) {
                    val targetApp = appRepository.findHandlerForPackage(
                        uri = link.uri,
                        mimeType = link.mimeType,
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
            val excludedPackages = preferencesRepository.excludedApps.first()
            val apps = withContext(Dispatchers.IO) {
                appRepository.findHandlers(
                    uri = link.uri,
                    mimeType = link.mimeType,
                    additionalPackages = additionalPackages,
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
            }
            val dispatchResult = linkRepository.dispatchLink(link, app)
            when (dispatchResult) {
                is LinkRepository.DispatchResult.Success -> {
                    _uiState.value = UiState.LaunchSuccess(app)
                }
                is LinkRepository.DispatchResult.Failure -> {
                    _uiState.value = UiState.Error(dispatchResult.message)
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
            if (sent) {
                withContext(Dispatchers.IO) {
                    shizukuManager.ensureRunning(getApplication(), token, pkg, action)
                }
            }
            onResult(sent)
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
            if (sent) {
                shizukuManager.refreshState()
            }
            onResult(sent)
        }
    }
}
