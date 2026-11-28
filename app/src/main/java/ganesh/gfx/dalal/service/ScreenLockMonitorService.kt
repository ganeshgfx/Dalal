package ganesh.gfx.dalal.service

import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import ganesh.gfx.dalal.MainActivity
import ganesh.gfx.dalal.R
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.shizuku.ShizukuManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class ScreenLockMonitorService : Service() {

    companion object {
        private const val TAG = "ScreenLockMonitor"
        private const val CHANNEL_ID = "auto_disable_lock_monitor"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_TRIGGER_DISABLE = "ganesh.gfx.dalal.action.TRIGGER_AUTO_DISABLE"
        private const val ALARM_REQUEST_CODE = 2001
        private const val WAKE_LOCK_TIMEOUT_MS = 60_000L

        fun start(context: Context) {
            val intent = Intent(context, ScreenLockMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ScreenLockMonitorService::class.java))
        }

        fun sync(context: Context, enabled: Boolean) {
            if (enabled) start(context) else stop(context)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var shizukuManager: ShizukuManager

    private val isTimerArmed = AtomicBoolean(false)
    private var coroutineTimerJob: Job? = null
    private var disableJob: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> scheduleAutoDisable()
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> cancelScheduledAutoDisable()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        preferencesRepository = PreferencesRepository(applicationContext)
        shizukuManager = ShizukuManager(packageManager)
        shizukuManager.registerListeners()

        createNotificationChannel()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter, RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TRIGGER_DISABLE) {
            triggerAutoDisableIfArmed()
        } else {
            // Ensure preference is still enabled; stop if not.
            serviceScope.launch {
                if (!preferencesRepository.autoDisableOnLock.first()) {
                    stopSelf()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        cancelScheduledAutoDisable()
        runCatching { unregisterReceiver(screenReceiver) }
        shizukuManager.unregisterListeners()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun scheduleAutoDisable() {
        serviceScope.launch {
            if (!preferencesRepository.autoDisableOnLock.first()) {
                stopSelf()
                return@launch
            }
            val delayMinutes = preferencesRepository.autoDisableDelayMinutes.first()
            val delayMs = delayMinutes.coerceAtLeast(1) * 60_000L

            cancelScheduledAutoDisable()
            isTimerArmed.set(true)

            val alarmManager = getSystemService(AlarmManager::class.java)
            val triggerAt = SystemClock.elapsedRealtime() + delayMs
            alarmManager?.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAt,
                alarmPendingIntent()
            )

            coroutineTimerJob = serviceScope.launch {
                delay(delayMs)
                triggerAutoDisableIfArmed()
            }
            Log.d(TAG, "Scheduled auto-disable in $delayMinutes min")
        }
    }

    private fun cancelScheduledAutoDisable() {
        isTimerArmed.set(false)
        coroutineTimerJob?.cancel()
        coroutineTimerJob = null
        val alarmManager = getSystemService(AlarmManager::class.java)
        alarmManager?.cancel(alarmPendingIntent())
    }

    private fun triggerAutoDisableIfArmed() {
        if (!isTimerArmed.compareAndSet(true, false)) return
        coroutineTimerJob?.cancel()
        coroutineTimerJob = null
        val alarmManager = getSystemService(AlarmManager::class.java)
        alarmManager?.cancel(alarmPendingIntent())

        if (!isDeviceLockedOrScreenOff()) {
            Log.d(TAG, "Skipping auto-disable: device is unlocked and interactive")
            return
        }

        if (disableJob?.isActive == true) return
        disableJob = serviceScope.launch {
            val powerManager = getSystemService(PowerManager::class.java)
            val wakeLock = powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "dalal:auto_disable_lock"
            )?.apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }

            try {
                if (!preferencesRepository.autoDisableOnLock.first()) {
                    stopSelf()
                    return@launch
                }
                if (!isDeviceLockedOrScreenOff()) return@launch

                val selectedPackages = preferencesRepository.appsToDisable.first()
                if (selectedPackages.isEmpty()) return@launch

                val toDisable = selectedPackages.filter { pkg ->
                    if (pkg == packageName) return@filter false
                    val appInfo = runCatching {
                        packageManager.getApplicationInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS)
                    }.getOrNull() ?: return@filter false
                    appInfo.enabled
                }
                if (toDisable.isEmpty()) return@launch

                val shizukuState = shizukuManager.prepareForEnable(
                    applicationContext,
                    preferencesRepository
                )
                if (shizukuState !is ShizukuManager.ShizukuState.Ready) {
                    Log.w(TAG, "Shizuku not ready for auto-disable: $shizukuState")
                    return@launch
                }

                for (pkg in toDisable) {
                    val result = shizukuManager.disablePackageAsync(pkg)
                    Log.d(TAG, "Auto-disable $pkg: success=${result.success}, msg=${result.message}")
                }

                shizukuManager.autoStopIfEnabled(applicationContext, preferencesRepository)
            } finally {
                if (wakeLock?.isHeld == true) {
                    runCatching { wakeLock.release() }
                }
            }
        }
    }

    private fun isDeviceLockedOrScreenOff(): Boolean {
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val powerManager = getSystemService(PowerManager::class.java)
        return (keyguardManager?.isKeyguardLocked == true) || (powerManager?.isInteractive == false)
    }

    private fun alarmPendingIntent(): PendingIntent {
        val intent = Intent(this, ScreenLockMonitorService::class.java).apply {
            action = ACTION_TRIGGER_DISABLE
        }
        return PendingIntent.getService(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Auto-disable on lock",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Monitors screen lock to automatically disable selected apps"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Auto-disable on lock active")
            .setContentText("Selected apps will be disabled after screen lock")
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()
    }
}
