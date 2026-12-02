package ganesh.gfx.dalal.ui.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import ganesh.gfx.dalal.data.AppRepository
import ganesh.gfx.dalal.data.LinkRepository
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.domain.model.AutoOpenFileRule
import ganesh.gfx.dalal.domain.model.IncomingFile
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.domain.model.OpenWithMode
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

class OpenWithViewModel(application: Application) : AndroidViewModel(application) {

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

    private val _uiState = MutableStateFlow<UiState>(UiState.CheckingRule)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    private val _shizukuUiState = MutableStateFlow<DispatcherViewModel.ShizukuUiState>(
        DispatcherViewModel.ShizukuUiState.Checking
    )
    val shizukuUiState: StateFlow<DispatcherViewModel.ShizukuUiState> = _shizukuUiState.asStateFlow()

    private val _mode = MutableStateFlow(OpenWithMode.OPEN)
    val mode: StateFlow<OpenWithMode> = _mode.asStateFlow()

    private val _showAllApps = MutableStateFlow(false)
    val showAllApps: StateFlow<Boolean> = _showAllApps.asStateFlow()

    private var currentFile: IncomingFile? = null

    init {
        preferencesRepository.attachShizuku(shizukuManager)
        shizukuManager.registerListeners()
        viewModelScope.launch {
            preferencesRepository.autoRestoreIfEmpty()
        }
        viewModelScope.launch {
            shizukuManager.state.collect { state ->
                _shizukuUiState.value = when (state) {
                    is ShizukuManager.ShizukuState.NotInstalled ->
                        DispatcherViewModel.ShizukuUiState.NotInstalled
                    is ShizukuManager.ShizukuState.NotRunning ->
                        DispatcherViewModel.ShizukuUiState.NotRunning
                    is ShizukuManager.ShizukuState.NoPermission ->
                        DispatcherViewModel.ShizukuUiState.NoPermission
                    is ShizukuManager.ShizukuState.Ready -> {
                        shizukuManager.bindService()
                        viewModelScope.launch {
                            preferencesRepository.autoRestoreIfEmpty()
                        }
                        DispatcherViewModel.ShizukuUiState.Ready
                    }
                    is ShizukuManager.ShizukuState.Error ->
                        DispatcherViewModel.ShizukuUiState.Error(state.message)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        shizukuManager.unregisterListeners()
    }

    fun setIncomingFile(file: IncomingFile) {
        currentFile = file
        _showAllApps.value = false
        _mode.value = if (file.isMultiple) OpenWithMode.SHARE else OpenWithMode.OPEN
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.logFile(file)
        }
        discoverApps()
    }

    fun setMode(newMode: OpenWithMode) {
        val file = currentFile ?: return
        if (file.isMultiple && newMode == OpenWithMode.OPEN) return
        if (_mode.value == newMode) return
        _mode.value = newMode
        discoverApps()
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

    private fun discoverApps() {
        val file = currentFile ?: return
        val currentMode = _mode.value
        val includeAll = _showAllApps.value
        val shouldCheckRule = !includeAll && currentMode == OpenWithMode.OPEN && !file.isMultiple
        _uiState.value = if (shouldCheckRule) UiState.CheckingRule else UiState.Loading

        viewModelScope.launch {
            if (shouldCheckRule) {
                val rules = preferencesRepository.autoOpenFileRules.first()
                val matchedRule = AutoOpenFileRule.findBestMatch(file, rules)
                if (matchedRule != null) {
                    val targetApp = appRepository.findFileHandlerForPackage(
                        file = file,
                        mode = currentMode,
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
                appRepository.findFileHandlers(
                    file = file,
                    mode = currentMode,
                    additionalPackages = additionalPackages + pinnedPackages,
                    excludedPackages = excludedPackages,
                    includeAllEnabled = includeAll
                )
            }

            _uiState.value = if (apps.isEmpty()) {
                UiState.NoAppsFound
            } else {
                UiState.AppsFound(apps)
            }
        }
    }

    fun selectApp(app: InstalledApp, isAutoOpen: Boolean = false) {
        val file = currentFile
        if (file == null) {
            _uiState.value = UiState.Error("No file to dispatch")
            return
        }
        val currentMode = _mode.value

        if (app.isEnabled) {
            if (isAutoOpen) {
                _uiState.value = UiState.AutoOpening(app)
                viewModelScope.launch {
                    delay(320L)
                    when (val result = linkRepository.dispatchFile(file, currentMode, app)) {
                        is LinkRepository.DispatchResult.Success -> _uiState.value = UiState.LaunchSuccess(app)
                        is LinkRepository.DispatchResult.Failure -> _uiState.value = UiState.Error(result.message)
                    }
                }
            } else {
                when (val result = linkRepository.dispatchFile(file, currentMode, app)) {
                    is LinkRepository.DispatchResult.Success -> _uiState.value = UiState.LaunchSuccess(app)
                    is LinkRepository.DispatchResult.Failure -> _uiState.value = UiState.Error(result.message)
                }
            }
            return
        }

        when (_shizukuUiState.value) {
            is DispatcherViewModel.ShizukuUiState.NotInstalled -> {
                _uiState.value = UiState.Error("Shizuku is not installed")
                return
            }
            is DispatcherViewModel.ShizukuUiState.NoPermission -> {
                shizukuManager.requestPermission()
                return
            }
            is DispatcherViewModel.ShizukuUiState.Error -> {
                _uiState.value = UiState.Error("Shizuku error")
                return
            }
            else -> { /* proceed */ }
        }

        _uiState.value = if (isAutoOpen) UiState.AutoOpening(app) else UiState.Enabling(app)
        val splashStartMs = SystemClock.elapsedRealtime()

        viewModelScope.launch {
            if (_shizukuUiState.value is DispatcherViewModel.ShizukuUiState.NotRunning) {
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

            val isEnabled = withContext(Dispatchers.IO) {
                shizukuManager.isPackageEnabled(app.packageName)
            }

            if (!isEnabled) {
                _uiState.value = UiState.Error("Package enable verification failed for ${app.appName}")
                return@launch
            }

            val resolvedComponent = withContext(Dispatchers.IO) {
                appRepository.resolveFileActivityAfterEnable(file, currentMode, app.packageName)
            }

            if (isAutoOpen) {
                val remaining = 320L - (SystemClock.elapsedRealtime() - splashStartMs)
                if (remaining > 0) delay(remaining)
            }

            when (val dispatchResult = linkRepository.dispatchFile(file, currentMode, app, resolvedComponent)) {
                is LinkRepository.DispatchResult.Success -> {
                    withContext(Dispatchers.IO) {
                        shizukuManager.autoStopIfEnabled(getApplication(), preferencesRepository)
                    }
                    _uiState.value = UiState.LaunchSuccess(app)
                }
                is LinkRepository.DispatchResult.Failure -> _uiState.value = UiState.Error(dispatchResult.message)
            }
        }
    }

    fun refreshShizukuState() {
        shizukuManager.refreshState()
    }
}
