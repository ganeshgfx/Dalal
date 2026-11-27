package ganesh.gfx.dalal.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import ganesh.gfx.dalal.domain.model.IncomingFile
import ganesh.gfx.dalal.domain.model.IncomingLink
import ganesh.gfx.dalal.domain.model.InstalledApp
import ganesh.gfx.dalal.domain.model.OpenWithMode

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

    /**
     * Forward an incoming file (single or multiple URIs) to the target application
     * in either OPEN (ACTION_VIEW) or SHARE (ACTION_SEND / ACTION_SEND_MULTIPLE) mode.
     */
    fun dispatchFile(
        file: IncomingFile,
        mode: OpenWithMode,
        targetApp: InstalledApp,
        resolvedComponent: ComponentName? = null
    ): DispatchResult {
        val targetComponent = resolvedComponent ?: targetApp.activityName
            .takeIf { it.isNotBlank() }
            ?.let { ComponentName(targetApp.packageName, it) }

        val clipData = ClipData.newRawUri(file.displayName ?: "file", file.primaryUri).apply {
            file.uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }

        val primaryIntent = buildFileDispatchIntent(
            file = file,
            mode = mode,
            clipData = clipData,
            targetComponent = targetComponent,
            packageName = targetApp.packageName
        )

        val targetLabel = targetComponent?.flattenToShortString() ?: targetApp.packageName

        return try {
            context.startActivity(primaryIntent)
            Log.i(TAG, "Successfully dispatched file ($mode) to $targetLabel")
            DispatchResult.Success
        } catch (e: ActivityNotFoundException) {
            if (targetComponent == null) {
                val fallbackMode = if (mode == OpenWithMode.OPEN) OpenWithMode.SHARE else OpenWithMode.OPEN
                if (fallbackMode == OpenWithMode.SHARE || !file.isMultiple) {
                    val fallbackIntent = buildFileDispatchIntent(
                        file = file,
                        mode = fallbackMode,
                        clipData = clipData,
                        targetComponent = null,
                        packageName = targetApp.packageName
                    )
                    try {
                        context.startActivity(fallbackIntent)
                        Log.i(TAG, "Successfully dispatched file ($fallbackMode fallback) to ${targetApp.packageName}")
                        return DispatchResult.Success
                    } catch (_: ActivityNotFoundException) {
                        // Fall through to report original error
                    }
                }
            }
            Log.e(TAG, "Activity not found for file dispatch: $targetLabel", e)
            DispatchResult.Failure("Application activity not found: ${e.message}")
        } catch (e: SecurityException) {
            Log.e(TAG, "Security error launching $targetLabel", e)
            DispatchResult.Failure("Permission denied: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dispatch file", e)
            DispatchResult.Failure("Launch failed: ${e.message}")
        }
    }

    private fun buildFileDispatchIntent(
        file: IncomingFile,
        mode: OpenWithMode,
        clipData: ClipData,
        targetComponent: ComponentName?,
        packageName: String
    ): Intent {
        val mime = file.mimeType ?: "*/*"
        return when (mode) {
            OpenWithMode.OPEN -> Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(file.primaryUri, mime)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                if (targetComponent != null) component = targetComponent else `package` = packageName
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
                    file.extraText?.let { putExtra(Intent.EXTRA_TEXT, it) }
                    file.extraSubject?.let { putExtra(Intent.EXTRA_SUBJECT, it) }
                    this.clipData = clipData
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (targetComponent != null) component = targetComponent else `package` = packageName
                }
            }
        }
    }
}
