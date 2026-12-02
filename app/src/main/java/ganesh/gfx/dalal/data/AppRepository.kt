package ganesh.gfx.dalal.data

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import ganesh.gfx.dalal.domain.model.IncomingFile
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.domain.model.OpenWithMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Discovers disabled applications that can handle a given URI.
 */
class AppRepository(
    private val pm: PackageManager,
    private val iconSizePx: Int = 96
) {

    companion object {
        private const val TAG = "AppRepository"
        private const val ICON_CACHE_MAX_ENTRIES = 300
    }

    private val iconCache = LruCache<String, ImageBitmap>(ICON_CACHE_MAX_ENTRIES)

    fun getCachedIcon(packageName: String): ImageBitmap? = iconCache.get(packageName)

    suspend fun loadIcon(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            iconCache.get(packageName)?.let { return@withContext it }
            val imageBitmap = try {
                val appInfo = pm.getApplicationInfo(packageName, PackageManager.MATCH_DISABLED_COMPONENTS)
                appInfo.loadIcon(pm)
                    .toBitmap(width = iconSizePx, height = iconSizePx)
                    .asImageBitmap()
                    .apply { prepareToDraw() }
            } catch (_: Exception) {
                null
            }
            if (imageBitmap != null) {
                iconCache.put(packageName, imageBitmap)
            }
            imageBitmap
        }
    }

    private data class CandidateApp(
        val packageName: String,
        val activityName: String,
        val appInfo: android.content.pm.ApplicationInfo,
        val isEnabled: Boolean,
        val enabledState: Int,
        val isSupported: Boolean = true
    )

    /**
     * Find disabled applications (and manually-added or all enabled applications)
     * matching the given URI.
     */
    suspend fun findHandlers(
        uri: Uri,
        mimeType: String? = null,
        additionalPackages: Set<String> = emptySet(),
        excludedPackages: Set<String> = emptySet(),
        includeAllEnabled: Boolean = false
    ): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            if (mimeType != null) setDataAndType(uri, mimeType) else data = uri
        }
        return queryCandidateApps(
            intent = intent,
            additionalPackages = additionalPackages,
            excludedPackages = excludedPackages,
            includeAllEnabled = includeAllEnabled
        ) { pkg ->
            Intent(Intent.ACTION_VIEW).apply {
                if (mimeType != null) setDataAndType(uri, mimeType) else data = uri
                `package` = pkg
            }
        }
    }

    /**
     * Find disabled (and manually-added or all enabled) applications that can open or share a file.
     */
    suspend fun findFileHandlers(
        file: IncomingFile,
        mode: OpenWithMode,
        additionalPackages: Set<String> = emptySet(),
        excludedPackages: Set<String> = emptySet(),
        includeAllEnabled: Boolean = false
    ): List<InstalledApp> {
        val intent = buildFileIntent(file, mode)
        return queryCandidateApps(
            intent = intent,
            additionalPackages = additionalPackages,
            excludedPackages = excludedPackages,
            includeAllEnabled = includeAllEnabled
        ) { pkg ->
            buildFileIntent(file, mode, pkg)
        }
    }

    private suspend fun queryCandidateApps(
        intent: Intent,
        additionalPackages: Set<String>,
        excludedPackages: Set<String>,
        includeAllEnabled: Boolean,
        scopedIntentFactory: (String) -> Intent
    ): List<InstalledApp> = withContext(Dispatchers.IO) {
        val resolveInfos: List<ResolveInfo> = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query intent activities", e)
            emptyList()
        }

        val seenPackages = HashSet<String>(resolveInfos.size)
        val candidates = ArrayList<CandidateApp>(resolveInfos.size)

        for (resolveInfo in resolveInfos) {
            val activityInfo = resolveInfo.activityInfo ?: continue
            val packageName = activityInfo.packageName
            if (packageName == "ganesh.gfx.dalal" || packageName in excludedPackages || !activityInfo.exported) continue
            if (!seenPackages.add(packageName)) continue

            val appInfo = activityInfo.applicationInfo ?: try {
                pm.getApplicationInfo(packageName, PackageManager.MATCH_DISABLED_COMPONENTS)
            } catch (_: PackageManager.NameNotFoundException) {
                continue
            }

            if (appInfo.enabled) {
                if (!includeAllEnabled && packageName !in additionalPackages) continue
                candidates.add(
                    CandidateApp(
                        packageName = packageName,
                        activityName = activityInfo.name,
                        appInfo = appInfo,
                        isEnabled = true,
                        enabledState = PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    )
                )
            } else {
                val enabledState = pm.getApplicationEnabledSetting(packageName)
                val isDisabled = enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                    enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                    enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
                if (!isDisabled) continue

                candidates.add(
                    CandidateApp(
                        packageName = packageName,
                        activityName = activityInfo.name,
                        appInfo = appInfo,
                        isEnabled = false,
                        enabledState = enabledState
                    )
                )
            }
        }

        // For pinned (additional) packages not found via queryIntentActivities
        // (e.g. disabled apps whose filters Android strips from resolve results),
        // explicitly query each one with a package-scoped intent so they always appear.
        val pinnedNotSeen = additionalPackages.filter { it !in seenPackages && it !in excludedPackages }
        for (pkg in pinnedNotSeen) {
            val scopedIntent = scopedIntentFactory(pkg)
            val infos = try {
                pm.queryIntentActivities(scopedIntent, PackageManager.MATCH_DISABLED_COMPONENTS)
            } catch (_: Exception) { emptyList() }

            val activityInfo = infos.firstOrNull { it.activityInfo?.exported == true }?.activityInfo
            val appInfo = activityInfo?.applicationInfo ?: try {
                pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
            } catch (_: PackageManager.NameNotFoundException) { continue }

            val enabledState = if (appInfo.enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                pm.getApplicationEnabledSetting(pkg)
            }

            seenPackages.add(pkg)
            candidates.add(
                CandidateApp(
                    packageName = pkg,
                    activityName = activityInfo?.name ?: "",
                    appInfo = appInfo,
                    isEnabled = appInfo.enabled,
                    enabledState = enabledState,
                    isSupported = activityInfo != null
                )
            )
        }

        if (includeAllEnabled) {
            val interactivePackages = getInteractivePackages()
            val installedApps = try {
                pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to list installed applications", e)
                emptyList()
            }
            for (appInfo in installedApps) {
                val packageName = appInfo.packageName
                if (packageName == "ganesh.gfx.dalal" || packageName in excludedPackages || packageName in seenPackages) {
                    continue
                }
                val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                if (isSystemApp && packageName !in interactivePackages) {
                    continue
                }
                val enabledState = if (appInfo.enabled) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    val state = pm.getApplicationEnabledSetting(packageName)
                    val isDisabled = state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                        state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                        state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
                    if (!isDisabled) continue
                    state
                }
                seenPackages.add(packageName)
                candidates.add(
                    CandidateApp(
                        packageName = packageName,
                        activityName = "",
                        appInfo = appInfo,
                        isEnabled = appInfo.enabled,
                        enabledState = enabledState,
                        isSupported = false
                    )
                )
            }
        }

        val resolved = coroutineScope {
            candidates.map { candidate ->
                async {
                    val appName = try {
                        candidate.appInfo.loadLabel(pm).toString()
                    } catch (_: Exception) {
                        candidate.packageName
                    }
                    val icon = if (candidate.isSupported || !includeAllEnabled) {
                        loadScaledIcon(candidate.appInfo)
                    } else {
                        null
                    }
                    InstalledApp(
                        packageName = candidate.packageName,
                        appName = appName,
                        icon = icon,
                        activityName = candidate.activityName,
                        isEnabled = candidate.isEnabled,
                        enabledState = candidate.enabledState,
                        isSupported = candidate.isSupported,
                        isSystemApp = (candidate.appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }
            }.awaitAll()
        }

        if (includeAllEnabled) {
            resolved.sortedWith(
                compareByDescending<InstalledApp> { it.isSupported }
                    .thenBy { it.isSystemApp }
                    .thenBy { it.appName.lowercase() }
            )
        } else {
            resolved
        }
    }

    private fun buildFileIntent(
        file: IncomingFile,
        mode: OpenWithMode,
        packageName: String? = null
    ): Intent {
        val mime = file.mimeType ?: "*/*"
        return when (mode) {
            OpenWithMode.OPEN -> Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(file.primaryUri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (packageName != null) `package` = packageName
            }
            OpenWithMode.SHARE -> {
                val action = if (file.isMultiple) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND
                Intent(action).apply {
                    type = mime
                    if (file.isMultiple) {
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(file.uris))
                    } else {
                        putExtra(Intent.EXTRA_STREAM, file.primaryUri)
                    }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (packageName != null) `package` = packageName
                }
            }
        }
    }

    private fun loadScaledIcon(appInfo: android.content.pm.ApplicationInfo): Bitmap? {
        return try {
            appInfo.loadIcon(pm)
                .toBitmap(width = iconSizePx, height = iconSizePx)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Returns package names of apps with a launcher activity or exported VIEW/SEND handler,
     * used to filter out non-interactive system packages (overlays, providers, APEX, etc.).
     */
    private fun getInteractivePackages(): Set<String> {
        val flags = PackageManager.MATCH_DISABLED_COMPONENTS
        val queries = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            Intent(Intent.ACTION_SEND).apply { type = "*/*" },
            Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "*/*" },
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(Intent.ACTION_VIEW).apply { setDataAndType(Uri.parse("content://"), "*/*") }
        )
        return queries.flatMapTo(HashSet()) { intent ->
            try {
                pm.queryIntentActivities(intent, flags)
                    .mapNotNull { it.activityInfo?.takeIf { info -> info.exported }?.packageName }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    /**
     * Returns package names of all currently disabled applications (excluding Dalal itself).
     */
    suspend fun getDisabledPackageNames(): Set<String> = withContext(Dispatchers.IO) {
        try {
            pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
                .mapNotNullTo(mutableSetOf()) { appInfo ->
                    if (appInfo.packageName == "ganesh.gfx.dalal" || appInfo.enabled) {
                        return@mapNotNullTo null
                    }
                    val enabledState = pm.getApplicationEnabledSetting(appInfo.packageName)
                    val isDisabled =
                        enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                            enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                            enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
                    if (isDisabled) appInfo.packageName else null
                }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list disabled packages", e)
            emptySet()
        }
    }

    /**
     * List launchable/user applications (optionally including disabled apps and
     * non-launchable web link handlers) so the user can pick apps in Settings.
     */
    suspend fun getEnabledApps(
        includeDisabled: Boolean = false,
        includeLinkHandlers: Boolean = false,
        includeAll: Boolean = false
    ): List<InstalledApp> =
        withContext(Dispatchers.IO) {
            try {
                val flags = if (includeDisabled || includeAll) PackageManager.MATCH_DISABLED_COMPONENTS else 0
                val linkHandlerPackages: Set<String> = if (includeLinkHandlers) {
                    val viewFlags = PackageManager.MATCH_DISABLED_COMPONENTS
                    val httpsHandlers = pm.queryIntentActivities(
                        Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
                        viewFlags
                    )
                    val httpHandlers = pm.queryIntentActivities(
                        Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")),
                        viewFlags
                    )
                    (httpsHandlers + httpHandlers)
                        .mapNotNull { it.activityInfo?.takeIf { info -> info.exported }?.packageName }
                        .toSet()
                } else {
                    emptySet()
                }

                val interactivePackages: Set<String> = if (includeAll) {
                    getInteractivePackages()
                } else {
                    emptySet()
                }

                val installedApps = pm.getInstalledApplications(flags)
                    .mapNotNull { appInfo ->
                        if (appInfo.packageName == "ganesh.gfx.dalal") return@mapNotNull null
                        if (appInfo.enabled) {
                            val isLaunchable = pm.getLaunchIntentForPackage(appInfo.packageName) != null
                            val isSupported = isLaunchable || appInfo.packageName in linkHandlerPackages
                            if (!includeAll && !isSupported) {
                                return@mapNotNull null
                            }
                            val isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                            if (includeAll && isSystemApp && !isSupported && appInfo.packageName !in interactivePackages) {
                                return@mapNotNull null
                            }
                            Triple(appInfo, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, isSupported)
                        } else if (includeDisabled) {
                            val enabledState = pm.getApplicationEnabledSetting(appInfo.packageName)
                            val isDisabled =
                                enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                                    enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                                    enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
                            if (!isDisabled) return@mapNotNull null
                            Triple(appInfo, enabledState, true)
                        } else {
                            null
                        }
                    }

                coroutineScope {
                    installedApps.map { (appInfo, enabledState, isSupported) ->
                        async {
                            val appName = try {
                                appInfo.loadLabel(pm).toString()
                            } catch (_: Exception) {
                                appInfo.packageName
                            }
                            InstalledApp(
                                packageName = appInfo.packageName,
                                appName = appName,
                                icon = null,
                                activityName = "",
                                isEnabled = appInfo.enabled,
                                enabledState = enabledState,
                                isSupported = isSupported,
                                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                            )
                        }
                    }.awaitAll()
                }.sortedWith(
                    compareByDescending<InstalledApp> { it.isSupported }
                        .thenBy { it.isSystemApp }
                        .thenBy { it.appName.lowercase() }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to list apps", e)
                emptyList()
            }
        }

    /**
     * Find a specific package's handler for a URI (used by auto-open link rules).
     */
    suspend fun findHandlerForPackage(
        uri: Uri,
        mimeType: String? = null,
        packageName: String
    ): InstalledApp? {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            if (mimeType != null) setDataAndType(uri, mimeType) else data = uri
            `package` = packageName
        }
        return findHandlerForIntent(intent, packageName)
    }

    /**
     * Find a specific package's handler for a file (used by auto-open file rules).
     */
    suspend fun findFileHandlerForPackage(
        file: IncomingFile,
        mode: OpenWithMode,
        packageName: String
    ): InstalledApp? {
        val intent = buildFileIntent(file, mode, packageName)
        return findHandlerForIntent(intent, packageName)
    }

    private suspend fun findHandlerForIntent(
        intent: Intent,
        packageName: String
    ): InstalledApp? = withContext(Dispatchers.IO) {
        val resolveInfos = try {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query handler for $packageName", e)
            emptyList()
        }

        val activityInfo = resolveInfos.firstOrNull { it.activityInfo?.exported == true }?.activityInfo
            ?: return@withContext null

        val appInfo = activityInfo.applicationInfo ?: try {
            pm.getApplicationInfo(packageName, PackageManager.MATCH_DISABLED_COMPONENTS)
        } catch (_: PackageManager.NameNotFoundException) {
            return@withContext null
        }

        val enabledState = if (appInfo.enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            pm.getApplicationEnabledSetting(packageName)
        }

        val appName = try {
            appInfo.loadLabel(pm).toString()
        } catch (_: Exception) {
            packageName
        }

        InstalledApp(
            packageName = packageName,
            appName = appName,
            icon = loadScaledIcon(appInfo),
            activityName = activityInfo.name,
            isEnabled = appInfo.enabled,
            enabledState = enabledState
        )
    }

    /**
     * Re-resolve the matching activity for a package after enabling it.
     */
    fun resolveActivityAfterEnable(uri: Uri, packageName: String): ComponentName? {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = uri
            `package` = packageName
        }
        return resolveComponent(intent, packageName)
    }

    /**
     * Re-resolve the matching file activity for a package after enabling it.
     */
    fun resolveFileActivityAfterEnable(
        file: IncomingFile,
        mode: OpenWithMode,
        packageName: String
    ): ComponentName? {
        val intent = buildFileIntent(file, mode, packageName)
        return resolveComponent(intent, packageName)
    }

    private fun resolveComponent(intent: Intent, packageName: String): ComponentName? {
        val resolveInfo = try {
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resolve activity after enable for $packageName", e)
            null
        }

        return resolveInfo?.activityInfo?.let {
            ComponentName(it.packageName, it.name)
        }
    }
}
