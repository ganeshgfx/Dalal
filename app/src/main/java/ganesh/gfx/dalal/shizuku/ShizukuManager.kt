package ganesh.gfx.dalal.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Process
import android.util.Log
import ganesh.gfx.dalal.BuildConfig
import ganesh.gfx.dalal.data.PreferencesRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

/**
 * Manages Shizuku lifecycle: installation detection, permission, binder,
 * and UserService binding for privileged package operations.
 */
class ShizukuManager(private val packageManager: PackageManager) {

    companion object {
        private const val TAG = "ShizukuManager"
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val DEFAULT_START_ACTION = "$SHIZUKU_PACKAGE.START"
        const val DEFAULT_STOP_ACTION = "$SHIZUKU_PACKAGE.STOP"
        private const val EXTRA_AUTH = "auth"
        private const val SERVICE_VERSION = 2
    }

    sealed class ShizukuState {
        data object NotInstalled : ShizukuState()
        data object NotRunning : ShizukuState()
        data object NoPermission : ShizukuState()
        data object Ready : ShizukuState()
        data class Error(val message: String) : ShizukuState()
    }

    private val _state = MutableStateFlow<ShizukuState>(ShizukuState.NotRunning)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private var packageManagerService: IPackageManagerService? = null
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                packageManagerService = IPackageManagerService.Stub.asInterface(binder)
                isBound = true
                Log.i(TAG, "UserService connected")
            } else {
                Log.e(TAG, "UserService binder invalid")
                _state.value = ShizukuState.Error("Service binder invalid")
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            packageManagerService = null
            isBound = false
            Log.w(TAG, "UserService disconnected")
        }
    }

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, PackageManagerServiceImpl::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("pkg_mgr")
        .tag("dalal_pkg_mgr")
        .debuggable(BuildConfig.DEBUG)
        .version(SERVICE_VERSION)

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.i(TAG, "Shizuku binder received")
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.w(TAG, "Shizuku binder dead")
        packageManagerService = null
        isBound = false
        _state.value = ShizukuState.NotRunning
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        Log.i(TAG, "Permission result: code=$requestCode, granted=${grantResult == PackageManager.PERMISSION_GRANTED}")
        refreshState()
    }

    fun registerListeners() {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshState()
    }

    fun unregisterListeners() {
        Shizuku.removeBinderReceivedListener(binderReceivedListener)
        Shizuku.removeBinderDeadListener(binderDeadListener)
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        unbindService()
    }

    fun refreshState() {
        _state.value = computeState()
    }

    private fun computeState(): ShizukuState {
        return try {
            // Check binder first so hidden/renamed Shizuku (or Sui) is detected when running
            if (Shizuku.pingBinder()) {
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    ShizukuState.NoPermission
                } else {
                    ShizukuState.Ready
                }
            } else if (!isShizukuInstalled(packageManager)) {
                ShizukuState.NotInstalled
            } else {
                ShizukuState.NotRunning
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error checking Shizuku state", e)
            ShizukuState.Error(e.message ?: "Unknown error")
        }
    }

    fun isShizukuInstalled(pm: PackageManager): Boolean {
        if (Shizuku.pingBinder()) return true
        return resolveShizukuPackage(pm) != null
    }

    /**
     * Resolve the installed Shizuku package name, supporting hidden/renamed packages
     * from thedjchi/Shizuku by querying receivers for DEFAULT_START_ACTION.
     */
    fun resolveShizukuPackage(
        pm: PackageManager,
        preferredPackage: String = "",
        startAction: String = ""
    ): String? {
        val preferred = preferredPackage.trim()
        if (preferred.isNotEmpty() && isPackageInstalled(pm, preferred)) {
            return preferred
        }
        if (isPackageInstalled(pm, SHIZUKU_PACKAGE)) {
            return SHIZUKU_PACKAGE
        }
        val action = startAction.trim().ifEmpty { DEFAULT_START_ACTION }
        return try {
            pm.queryBroadcastReceivers(Intent(action), PackageManager.MATCH_ALL)
                .firstOrNull()
                ?.activityInfo
                ?.packageName
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query Shizuku broadcast receivers", e)
            null
        }
    }

    private fun isPackageInstalled(pm: PackageManager, packageName: String): Boolean {
        return try {
            pm.getPackageInfo(packageName, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun requestPermission(requestCode: Int = 0) {
        try {
            Shizuku.requestPermission(requestCode)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request permission", e)
            _state.value = ShizukuState.Error("Permission request failed: ${e.message}")
        }
    }

    /**
     * Send start or stop broadcast intent supported by thedjchi/Shizuku fork.
     */
    fun sendControlBroadcast(
        context: Context,
        start: Boolean,
        authToken: String,
        preferredPackage: String = "",
        customAction: String = ""
    ): Boolean {
        val pm = context.packageManager
        val trimmedAction = customAction.trim()
        val targetPackage = resolveShizukuPackage(
            pm = pm,
            preferredPackage = preferredPackage,
            startAction = if (start) trimmedAction else ""
        ) ?: return false

        val defaultAction = if (start) DEFAULT_START_ACTION else DEFAULT_STOP_ACTION
        val packageAction = "$targetPackage.${if (start) "START" else "STOP"}"
        val candidateActions = if (trimmedAction.isNotEmpty()) {
            listOf(trimmedAction)
        } else {
            listOf(defaultAction, packageAction).distinct()
        }

        var action = candidateActions.first()
        var resolvedReceiver: android.content.pm.ActivityInfo? = null
        for (candidate in candidateActions) {
            val info = runCatching {
                pm.queryBroadcastReceivers(
                    Intent(candidate).setPackage(targetPackage),
                    PackageManager.MATCH_ALL
                ).firstOrNull()?.activityInfo
            }.getOrNull()
            if (info != null) {
                action = candidate
                resolvedReceiver = info
                break
            }
        }

        return try {
            if (!start) {
                unbindService()
            }
            val cleanToken = authToken.trim()
                .replaceFirst(Regex("^auth:\\s*", RegexOption.IGNORE_CASE), "")
            val fallbackReceiverClass = if (start) {
                "moe.shizuku.manager.receiver.ManualStartReceiver"
            } else {
                "moe.shizuku.manager.receiver.ManualStopReceiver"
            }
            val explicitComponent = when {
                resolvedReceiver != null ->
                    ComponentName(resolvedReceiver.packageName, resolvedReceiver.name)
                else -> runCatching {
                    val cn = ComponentName(targetPackage, fallbackReceiverClass)
                    pm.getReceiverInfo(cn, 0)
                    cn
                }.getOrNull()
            }

            val intent = Intent(action).apply {
                if (explicitComponent != null) {
                    component = explicitComponent
                } else {
                    setPackage(targetPackage)
                }
                addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)
                if (cleanToken.isNotEmpty()) {
                    putExtra(EXTRA_AUTH, cleanToken)
                }
            }
            context.sendBroadcast(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send Shizuku ${if (start) "start" else "stop"} broadcast", e)
            false
        }
    }

    fun startShizuku(
        context: Context,
        authToken: String,
        preferredPackage: String = "",
        startAction: String = ""
    ): Boolean {
        return sendControlBroadcast(
            context = context,
            start = true,
            authToken = authToken,
            preferredPackage = preferredPackage,
            customAction = startAction
        )
    }

    fun stopShizuku(
        context: Context,
        authToken: String,
        preferredPackage: String = "",
        stopAction: String = ""
    ): Boolean {
        return sendControlBroadcast(
            context = context,
            start = false,
            authToken = authToken,
            preferredPackage = preferredPackage,
            customAction = stopAction
        )
    }

    /**
     * Start Shizuku if currently NotRunning and wait briefly for binder to come up.
     */
    suspend fun ensureRunning(
        context: Context,
        authToken: String,
        preferredPackage: String = "",
        startAction: String = "",
        timeoutMs: Long = 5000L
    ): ShizukuState {
        refreshState()
        if (_state.value != ShizukuState.NotRunning) {
            return _state.value
        }
        if (!startShizuku(context, authToken, preferredPackage, startAction)) {
            return _state.value
        }
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            delay(250L)
            refreshState()
            if (_state.value != ShizukuState.NotRunning) {
                return _state.value
            }
        }
        return _state.value
    }

    /**
     * If Shizuku is NotRunning and fork auto-start is enabled, attempt to start it.
     */
    suspend fun prepareForEnable(context: Context, prefs: PreferencesRepository): ShizukuState {
        refreshState()
        if (_state.value == ShizukuState.NotRunning &&
            prefs.shizukuForkIntegration.first() &&
            prefs.shizukuAutoStart.first()
        ) {
            return ensureRunning(
                context = context,
                authToken = prefs.shizukuAuthToken.first(),
                preferredPackage = prefs.shizukuPackage.first(),
                startAction = prefs.shizukuStartAction.first()
            )
        }
        return _state.value
    }

    /**
     * If fork auto-stop is enabled, stop Shizuku after use.
     */
    suspend fun autoStopIfEnabled(context: Context, prefs: PreferencesRepository) {
        if (prefs.shizukuForkIntegration.first() && prefs.shizukuAutoStop.first()) {
            stopShizuku(
                context = context,
                authToken = prefs.shizukuAuthToken.first(),
                preferredPackage = prefs.shizukuPackage.first(),
                stopAction = prefs.shizukuStopAction.first()
            )
        }
    }

    fun bindService() {
        if (isBound) return
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind UserService", e)
            _state.value = ShizukuState.Error("Bind failed: ${e.message}")
        }
    }

    private fun unbindService() {
        if (!isBound) return
        try {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unbind UserService", e)
        }
        packageManagerService = null
        isBound = false
    }

    /**
     * Enable a package using Shizuku UserService.
     * Returns OperationResult. Caller should run on background thread.
     */
    fun enablePackage(packageName: String): OperationResult {
        return runPackageOperation(packageName) { service, pkg, userId ->
            service.enablePackage(pkg, userId)
        }
    }

    /**
     * Disable a package using Shizuku UserService.
     * Returns OperationResult. Caller should run on background thread.
     */
    fun disablePackage(packageName: String): OperationResult {
        return runPackageOperation(packageName) { service, pkg, userId ->
            service.disablePackage(pkg, userId)
        }
    }

    private inline fun runPackageOperation(
        packageName: String,
        operation: (IPackageManagerService, String, Int) -> OperationResult
    ): OperationResult {
        val service = packageManagerService
            ?: return OperationResult(false, -1, "UserService not connected")

        val userId = Process.myUid() / 100_000
        return try {
            operation(service, packageName, userId)
        } catch (e: Exception) {
            Log.e(TAG, "Package operation failed for $packageName", e)
            OperationResult(false, -1, "Exception: ${e.message}")
        }
    }

    /**
     * Check if package is currently enabled.
     */
    fun isPackageEnabled(packageName: String): Boolean {
        val service = packageManagerService ?: return false
        val userId = Process.myUid() / 100_000
        return try {
            service.isPackageEnabled(packageName, userId)
        } catch (e: Exception) {
            Log.e(TAG, "isPackageEnabled failed", e)
            false
        }
    }

    /**
     * Suspend wrapper: binds service and waits for connection, then enables package.
     */
    suspend fun enablePackageAsync(packageName: String): OperationResult {
        return runPackageOperationAsync(packageName) { service, pkg, userId ->
            service.enablePackage(pkg, userId)
        }
    }

    /**
     * Suspend wrapper: binds service and waits for connection, then disables package.
     */
    suspend fun disablePackageAsync(packageName: String): OperationResult {
        return runPackageOperationAsync(packageName) { service, pkg, userId ->
            service.disablePackage(pkg, userId)
        }
    }

    private suspend inline fun runPackageOperationAsync(
        packageName: String,
        operation: (IPackageManagerService, String, Int) -> OperationResult
    ): OperationResult {
        if (_state.value != ShizukuState.Ready) {
            return OperationResult(false, -1, "Shizuku not ready: ${_state.value}")
        }

        if (!isBound) {
            val bound = awaitServiceBind()
            if (!bound) {
                return OperationResult(false, -1, "Failed to bind UserService")
            }
        }

        return runPackageOperation(packageName, operation)
    }

    suspend fun isServiceReady(): Boolean {
        if (_state.value != ShizukuState.Ready) return false
        return isBound || awaitServiceBind()
    }

    suspend fun readFileAsync(path: String): String? {
        if (!isServiceReady()) return null
        return try {
            packageManagerService?.readTextFile(path)
        } catch (e: Exception) {
            Log.e(TAG, "readFileAsync failed: $path", e)
            null
        }
    }

    suspend fun writeFileAsync(path: String, content: String): Boolean {
        if (_state.value != ShizukuState.Ready) return false
        if (!isBound && !awaitServiceBind()) return false
        return try {
            packageManagerService?.writeTextFile(path, content) ?: false
        } catch (e: Exception) {
            Log.e(TAG, "writeFileAsync failed: $path", e)
            false
        }
    }

    private suspend fun awaitServiceBind(): Boolean = suspendCancellableCoroutine { continuation ->
        val tempConnection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                if (binder != null && binder.pingBinder()) {
                    packageManagerService = IPackageManagerService.Stub.asInterface(binder)
                    isBound = true
                    if (continuation.isActive) continuation.resume(true)
                } else {
                    if (continuation.isActive) continuation.resume(false)
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                packageManagerService = null
                isBound = false
            }
        }
        try {
            Shizuku.bindUserService(userServiceArgs, tempConnection)
        } catch (e: Exception) {
            if (continuation.isActive) continuation.resume(false)
        }
    }
}
