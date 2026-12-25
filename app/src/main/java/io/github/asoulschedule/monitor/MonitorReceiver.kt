package io.github.asoulschedule.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

/**
 * 监控触发入口：闹钟 tick / 开机完成 / 应用更新。
 * 仅在轮询期间持有带 60 秒超时的 partial WakeLock（用完即释），绝不常驻持锁；
 * 网络请求在 goAsync 的后台线程执行，完成后立即 finish。
 */
class MonitorReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val pm = context.getSystemService(PowerManager::class.java)
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "asoulschedule:MonitorTick")
        wakeLock.acquire(LiveMonitor.WAKE_LOCK_TIMEOUT_MS)
        val isTick = intent.action == LiveMonitor.ACTION_TICK
        Thread {
            try {
                runCatching {
                    if (isTick) LiveMonitor.pollOnce(context)
                    else LiveMonitor.rescheduleIfEnabled(context) // BOOT_COMPLETED / MY_PACKAGE_REPLACED
                }
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
                pending.finish()
            }
        }.start()
    }
}