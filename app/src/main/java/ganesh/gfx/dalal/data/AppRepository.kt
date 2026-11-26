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
     * Find all disabled applications matching the given URI.
     * Only returns apps that are currently disabled but could handle the URI if enabled.
     */
    fun findDisabledHandlers(uri: Uri, mimeType: String? = null): List<InstalledApp> {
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
            processResolveInfo(resolveInfo)
        }.distinctBy { it.packageName }
    }

    private fun processResolveInfo(resolveInfo: ResolveInfo): InstalledApp? {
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

        // Only include disabled packages
        if (appInfo.enabled) return null

        val enabledState = pm.getApplicationEnabledSetting(packageName)
        // Filter: only actually disabled states
        if (enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED &&
            enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER &&
            enabledState != PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
        ) {
            return null
        }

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
            isEnabled = false,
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
