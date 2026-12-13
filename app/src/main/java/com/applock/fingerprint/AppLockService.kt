package com.applock.fingerprint

import android.app.*
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat

class AppLockService : Service() {

    private lateinit var manager: AppLockManager
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            checkForeground()
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        manager = AppLockManager(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildNotification())
        isRunning = true
        handler.post(ticker)
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkForeground() {
        val fg = foregroundPackage() ?: return
        if (fg == packageName) { lastLocked = null; return }

        val unlocked = recentlyUnlocked[fg] ?: 0L
        val timeout = manager.getLockTimeout(fg)
        if (System.currentTimeMillis() - unlocked < timeout) return

        if (manager.isAppLocked(fg)) {
            if (!lockScreenShowing && lastLocked != fg) {
                lastLocked = fg
                lockScreenShowing = true
                startActivity(Intent(this, LockScreenActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(LockScreenActivity.EXTRA_PKG, fg)
                    putExtra(LockScreenActivity.EXTRA_METHOD, manager.getAuthMethod(fg).name)
                })
            }
        } else {
            if (lastLocked == fg) lastLocked = null
        }
    }

    private fun foregroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val t = System.currentTimeMillis()
        return usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, t - 10_000, t)
            ?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(
                    NotificationChannel(CH, "App Lock", NotificationManager.IMPORTANCE_LOW)
                        .apply { setShowBadge(false) }
                )
        }
    }

    private fun buildNotification(): Notification {
        val pi = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH)
            .setContentTitle("App Lock Active")
            .setContentText("Your apps are protected by fingerprint")
            .setSmallIcon(R.drawable.ic_lock)
            .setContentIntent(pi).setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW).build()
    }

    companion object {
        var isRunning = false
        var lockScreenShowing = false
        var lastLocked: String? = null
        val recentlyUnlocked = mutableMapOf<String, Long>()
        private const val NOTIF_ID = 9001
        private const val CH = "app_lock_ch"

        fun markUnlocked(pkg: String) {
            recentlyUnlocked[pkg] = System.currentTimeMillis()
            lockScreenShowing = false; lastLocked = null
        }
        fun onDismissed() { lockScreenShowing = false; lastLocked = null }
    }
}
