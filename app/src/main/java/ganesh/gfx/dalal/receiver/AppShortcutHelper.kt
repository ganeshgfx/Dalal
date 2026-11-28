package ganesh.gfx.dalal.receiver

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import androidx.core.graphics.drawable.toBitmap
import ganesh.gfx.dalal.domain.model.InstalledApp

object AppShortcutHelper {

    private const val SHORTCUT_ICON_SIZE_PX = 192

    fun isPinSupported(context: Context): Boolean {
        val shortcutManager = context.getSystemService(ShortcutManager::class.java)
        return shortcutManager != null && shortcutManager.isRequestPinShortcutSupported
    }

    fun pinAppShortcut(context: Context, app: InstalledApp): Boolean {
        val shortcutManager = context.getSystemService(ShortcutManager::class.java)
            ?: return false
        if (!shortcutManager.isRequestPinShortcutSupported) return false

        val pm = context.packageManager
        val icon = runCatching {
            val appInfo = pm.getApplicationInfo(app.packageName, PackageManager.MATCH_DISABLED_COMPONENTS)
            val bitmap = appInfo.loadIcon(pm).toBitmap(
                width = SHORTCUT_ICON_SIZE_PX,
                height = SHORTCUT_ICON_SIZE_PX
            )
            Icon.createWithBitmap(bitmap)
        }.getOrElse {
            Icon.createWithResource(context, ganesh.gfx.dalal.R.mipmap.ic_launcher)
        }

        val shortcutInfo = ShortcutInfo.Builder(context, "app_${app.packageName}")
            .setShortLabel(app.appName)
            .setLongLabel(app.appName)
            .setIcon(icon)
            .setIntent(ShortcutLaunchActivity.createLaunchIntent(context, app.packageName))
            .build()

        return shortcutManager.requestPinShortcut(shortcutInfo, null)
    }
}
