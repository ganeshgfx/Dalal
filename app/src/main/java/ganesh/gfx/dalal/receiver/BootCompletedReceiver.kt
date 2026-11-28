package ganesh.gfx.dalal.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import ganesh.gfx.dalal.data.PreferencesRepository
import ganesh.gfx.dalal.service.ScreenLockMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val enabled = PreferencesRepository(context.applicationContext).autoDisableOnLock.first()
                if (enabled) {
                    ScreenLockMonitorService.start(context.applicationContext)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
