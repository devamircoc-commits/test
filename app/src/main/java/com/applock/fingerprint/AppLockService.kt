package com.applock.fingerprint

import android.app.*
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.*
import androidx.core.app.NotificationCompat

class AppLockService : Service() {

    private lateinit var manager: AppLockManager
    private lateinit var nm: NotificationManager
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
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIF_ID, buildServiceNotification())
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
                showLockScreen(fg, manager.getAuthMethod(fg).name)
            }
        } else {
            if (lastLocked == fg) lastLocked = null
        }
    }

    private fun showLockScreen(pkg: String, method: String) {
        val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(LockScreenActivity.EXTRA_PKG, pkg)
            putExtra(LockScreenActivity.EXTRA_METHOD, method)
        }

        // Full-screen intent: works on Samsung even when activity-from-background is blocked
        val pi = PendingIntent.getActivity(
            this, pkg.hashCode(), lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(this, LOCK_CH)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentTitle("App Locked")
            .setContentText("Fingerprint required to open this app")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(false)
            .setOngoing(true)
            .build()
        nm.notify(LOCK_NOTIF_ID, notif)
    }

    private fun foregroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val t = System.currentTimeMillis()
        // INTERVAL_BEST gives the most up-to-date data on Samsung
        return usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, t - 5_000, t)
            ?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "App Lock Service", NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) }
            )
            nm.createNotificationChannel(
                NotificationChannel(LOCK_CH, "App Lock Screen", NotificationManager.IMPORTANCE_HIGH).apply {
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            )
        }
    }

    private fun buildServiceNotification(): Notification {
        val pi = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CH)
            .setContentTitle("App Lock Active")
            .setContentText("Your apps are protected")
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
        private const val LOCK_NOTIF_ID = 9002
        private const val CH = "app_lock_ch"
        private const val LOCK_CH = "app_lock_screen_ch"

        fun markUnlocked(pkg: String) {
            recentlyUnlocked[pkg] = System.currentTimeMillis()
            lockScreenShowing = false
            lastLocked = null
        }
        fun onDismissed() {
            lockScreenShowing = false
            lastLocked = null
        }
        fun cancelLockNotif(ctx: android.content.Context) {
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .cancel(LOCK_NOTIF_ID)
        }
    }
}
