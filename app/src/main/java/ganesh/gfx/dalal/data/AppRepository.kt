package ganesh.gfx.dalal.data

import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.util.Log
import ganesh.gfx.dalal.domain.model.InstalledApp

/**
 * Discovers disabled applications that can handle a given URI.
 */
class AppRepository(private val pm: PackageManager) {

    companion object {
        private const val TAG = "AppRepository"
    }

    /**
     * Find disabled applications (and manually-added or all enabled applications)
     * matching the given URI.
     */
    fun findHandlers(
        uri: Uri,
        mimeType: String? = null,
        additionalPackages: Set<String> = emptySet(),
        includeAllEnabled: Boolean = false
    ): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = uri
            if (mimeType != null) type = mimeType
        }

        val flags = PackageManager.MATCH_DISABLED_COMPONENTS or
                PackageManager.MATCH_DEFAULT_ONLY

        val resolveInfos: List<ResolveInfo> = try {
            pm.queryIntentActivities(intent, flags)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query intent activities", e)
            emptyList()
        }

        Log.d(TAG, "Found ${resolveInfos.size} total handlers for $uri")

        // Also try without MATCH_DEFAULT_ONLY for broader coverage
        val additionalInfos: List<ResolveInfo> = try {
            pm.queryIntentActivities(
                intent,
                PackageManager.MATCH_DISABLED_COMPONENTS
            )
        } catch (e: Exception) {
            emptyList()
        }

        val allInfos = (resolveInfos + additionalInfos)
            .distinctBy { "${it.activityInfo.packageName}/${it.activityInfo.name}" }

        return allInfos.mapNotNull { resolveInfo ->
            processResolveInfo(resolveInfo, additionalPackages, includeAllEnabled)
        }.distinctBy { it.packageName }
    }

    private fun processResolveInfo(
        resolveInfo: ResolveInfo,
        additionalPackages: Set<String>,
        includeAllEnabled: Boolean
    ): InstalledApp? {
        val activityInfo = resolveInfo.activityInfo ?: return null
        val packageName = activityInfo.packageName

        // Skip our own package
        if (packageName == "ganesh.gfx.dalal") return null

        // Check if activity is exported (required to launch)
        if (!activityInfo.exported) return null

        // Get application info to check enabled state
        val appInfo = try {
            pm.getApplicationInfo(
                packageName,
                PackageManager.MATCH_DISABLED_COMPONENTS
            )
        } catch (e: PackageManager.NameNotFoundException) {
            Log.d(TAG, "Package not found: $packageName")
            return null
        }

        val enabledState = pm.getApplicationEnabledSetting(packageName)
        val isDisabled = !appInfo.enabled && (
            enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
            enabledState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
        )
        val isIncludedEnabled = appInfo.enabled && (includeAllEnabled || packageName in additionalPackages)

        if (!isDisabled && !isIncludedEnabled) return null

        val appName = try {
            appInfo.loadLabel(pm).toString()
        } catch (_: Exception) {
            packageName
        }

        val icon = try {
            appInfo.loadIcon(pm)
        } catch (_: Exception) {
            null
        }

        return InstalledApp(
            packageName = packageName,
            appName = appName,
            icon = icon,
            activityName = activityInfo.name,
            isEnabled = appInfo.enabled,
            enabledState = enabledState
        )
    }

    /**
     * List enabled launchable/user applications so the user can pick additional
     * enabled apps in Settings.
     */
    fun getEnabledApps(): List<InstalledApp> {
        return try {
            pm.getInstalledApplications(0)
                .asSequence()
                .filter { appInfo ->
                    appInfo.enabled &&
                        appInfo.packageName != "ganesh.gfx.dalal" &&
                        pm.getLaunchIntentForPackage(appInfo.packageName) != null
                }
                .map { appInfo ->
                    val appName = try {
                        appInfo.loadLabel(pm).toString()
                    } catch (_: Exception) {
                        appInfo.packageName
                    }
                    val icon = try {
                        appInfo.loadIcon(pm)
                    } catch (_: Exception) {
                        null
                    }
                    InstalledApp(
                        packageName = appInfo.packageName,
                        appName = appName,
                        icon = icon,
                        activityName = "",
                        isEnabled = true,
                        enabledState = pm.getApplicationEnabledSetting(appInfo.packageName)
                    )
                }
                .sortedBy { it.appName.lowercase() }
                .toList()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list enabled apps", e)
            emptyList()
        }
    }

    /**
     * Re-resolve the matching activity for a package after enabling it.
     */
    fun resolveActivityAfterEnable(uri: Uri, packageName: String): ComponentName? {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = uri
            `package` = packageName
        }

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
