package ganesh.gfx.dalal.data

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import ganesh.gfx.dalal.domain.model.IncomingLink
import ganesh.gfx.dalal.domain.model.InstalledApp

/**
 * Handles building and dispatching intents to target applications.
 */
class LinkRepository(private val context: Context) {

    companion object {
        private const val TAG = "LinkRepository"
    }

    sealed class DispatchResult {
        data object Success : DispatchResult()
        data class Failure(val message: String) : DispatchResult()
    }

    /**
     * Forward the incoming link to the target application.
     * Uses explicit component targeting.
     */
    fun dispatchLink(
        incomingLink: IncomingLink,
        targetApp: InstalledApp,
        resolvedComponent: ComponentName? = null
    ): DispatchResult {
        val targetComponent = resolvedComponent ?: targetApp.activityName
            .takeIf { it.isNotBlank() }
            ?.let { ComponentName(targetApp.packageName, it) }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            data = incomingLink.uri
            if (incomingLink.originalAction != Intent.ACTION_SEND) {
                if (incomingLink.mimeType != null) {
                    type = incomingLink.mimeType
                }
                incomingLink.categories.forEach { addCategory(it) }
            }
            if (targetComponent != null) {
                component = targetComponent
            } else {
                `package` = targetApp.packageName
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val targetLabel = targetComponent?.flattenToShortString() ?: targetApp.packageName

        return try {
            context.startActivity(viewIntent)
            Log.i(TAG, "Successfully dispatched to $targetLabel")
            DispatchResult.Success
        } catch (e: ActivityNotFoundException) {
            if (targetComponent == null) {
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, incomingLink.uri.toString())
                    `package` = targetApp.packageName
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(sendIntent)
                    Log.i(TAG, "Successfully dispatched ACTION_SEND to ${targetApp.packageName}")
                    return DispatchResult.Success
                } catch (_: ActivityNotFoundException) {
                    // Fall through to report original error
                }
            }
            Log.e(TAG, "Activity not found: $targetLabel", e)
            DispatchResult.Failure("Application activity not found: ${e.message}")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security error launching $targetLabel", e)
            DispatchResult.Failure("Permission denied: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dispatch link", e)
            DispatchResult.Failure("Launch failed: ${e.message}")
        }
    }
}
