package ganesh.gfx.dalal.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import ganesh.gfx.dalal.R
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.receiver.ShortcutLaunchActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AppShortcutWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val PREFS_NAME = "app_shortcut_widgets"
        private const val KEY_PREFIX = "pkg_"
        private const val ACTION_WIDGET_PINNED = "ganesh.gfx.dalal.action.WIDGET_PINNED"
        private const val EXTRA_PACKAGE_NAME = "package_name"
        private const val ICON_SIZE_PX = 256

        fun saveWidgetPackage(context: Context, appWidgetId: Int, packageName: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString("$KEY_PREFIX$appWidgetId", packageName)
                .apply()
        }

        fun getWidgetPackage(context: Context, appWidgetId: Int): String? {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString("$KEY_PREFIX$appWidgetId", null)
        }

        fun deleteWidgetPackage(context: Context, appWidgetId: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove("$KEY_PREFIX$appWidgetId")
                .apply()
        }

        fun getActiveWidgetPackages(context: Context): Set<String> {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, AppShortcutWidgetProvider::class.java)
            )
            return ids.asIterable().mapNotNull { id ->
                getWidgetPackage(context, id)?.takeIf { it.isNotBlank() }
            }.toSet()
        }

        fun updateWidget(context: Context, appWidgetId: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val views = buildRemoteViews(context, appWidgetId)
            manager.updateAppWidget(appWidgetId, views)
        }

        fun requestPinWidget(context: Context, packageName: String): Boolean {
            val appWidgetManager = context.getSystemService(AppWidgetManager::class.java)
                ?: return false
            if (!appWidgetManager.isRequestPinAppWidgetSupported) return false

            val provider = ComponentName(context, AppShortcutWidgetProvider::class.java)
            val callbackIntent = Intent(context, AppShortcutWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_PINNED
                putExtra(EXTRA_PACKAGE_NAME, packageName)
            }
            val successCallback = PendingIntent.getBroadcast(
                context,
                packageName.hashCode(),
                callbackIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            return appWidgetManager.requestPinAppWidget(provider, null, successCallback)
        }

        private fun buildRemoteViews(context: Context, appWidgetId: Int): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_app_shortcut)
            val pkg = getWidgetPackage(context, appWidgetId)

            if (pkg.isNullOrBlank()) {
                views.setImageViewResource(R.id.widget_app_icon, R.mipmap.ic_launcher)
                views.setContentDescription(R.id.widget_app_icon, "Tap to setup")
                val configIntent = Intent(context, WidgetConfigActivity::class.java).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                val pendingIntent = PendingIntent.getActivity(
                    context,
                    appWidgetId,
                    configIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
                return views
            }

            val pm = context.packageManager
            val appInfo = runCatching {
                pm.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
            }.getOrNull()

            if (appInfo == null) {
                views.setImageViewResource(R.id.widget_app_icon, R.mipmap.ic_launcher)
                views.setContentDescription(R.id.widget_app_icon, "Unavailable")
                return views
            }

            val label = runCatching { appInfo.loadLabel(pm).toString() }.getOrDefault(pkg)
            val iconBitmap = runCatching {
                appInfo.loadIcon(pm).toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX)
            }.getOrNull()

            if (iconBitmap != null) {
                views.setImageViewBitmap(R.id.widget_app_icon, iconBitmap)
            } else {
                views.setImageViewResource(R.id.widget_app_icon, R.mipmap.ic_launcher)
            }
            views.setContentDescription(R.id.widget_app_icon, label)

            val launchIntent = ShortcutLaunchActivity.createLaunchIntent(context, pkg)
            val pendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            return views
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_PINNED) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID
            )
            val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID && !pkg.isNullOrBlank()) {
                saveWidgetPackage(context, appWidgetId, pkg)
                updateWidget(context, appWidgetId)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        PreferencesRepository(context.applicationContext).addWidgetApp(pkg)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            appWidgetManager.updateAppWidget(appWidgetId, buildRemoteViews(context, appWidgetId))
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        val removedPackages = appWidgetIds.asIterable()
            .mapNotNull { getWidgetPackage(context, it) }
            .toSet()
        for (appWidgetId in appWidgetIds) {
            deleteWidgetPackage(context, appWidgetId)
        }
        if (removedPackages.isNotEmpty()) {
            val activePackages = getActiveWidgetPackages(context)
            val toRemove = removedPackages - activePackages
            if (toRemove.isNotEmpty()) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val prefs = PreferencesRepository(context.applicationContext)
                        for (pkg in toRemove) {
                            prefs.removeWidgetApp(pkg)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
