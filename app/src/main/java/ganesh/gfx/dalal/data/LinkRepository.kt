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
        val targetComponent = resolvedComponent ?: ComponentName(
            targetApp.packageName,
            targetApp.activityName
        )

        val intent = when (incomingLink.originalAction) {
            Intent.ACTION_SEND -> {
                // Convert ACTION_SEND to ACTION_VIEW for the target
                Intent(Intent.ACTION_VIEW).apply {
                    data = incomingLink.uri
                    component = targetComponent
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            else -> {
                Intent(Intent.ACTION_VIEW).apply {
                    data = incomingLink.uri
                    if (incomingLink.mimeType != null) {
                        type = incomingLink.mimeType
                    }
                    component = targetComponent
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    // Preserve original categories
                    incomingLink.categories.forEach { addCategory(it) }
                }
            }
        }

        return try {
            context.startActivity(intent)
            Log.i(TAG, "Successfully dispatched to ${targetComponent.flattenToShortString()}")
            DispatchResult.Success
        } catch (e: ActivityNotFoundException) {
            Log.e(TAG, "Activity not found: ${targetComponent.flattenToShortString()}", e)
            DispatchResult.Failure("Application activity not found: ${e.message}")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security error launching ${targetComponent.flattenToShortString()}", e)
            DispatchResult.Failure("Permission denied: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dispatch link", e)
            DispatchResult.Failure("Launch failed: ${e.message}")
        }
    }
}
