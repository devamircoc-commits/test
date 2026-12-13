package com.applock.fingerprint

import android.app.*
import android.app.usage.UsageStatsManager
import android.content.*
import android.graphics.PixelFormat
import android.os.*
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat

class AppLockService : Service() {

    private lateinit var manager: AppLockManager
    private lateinit var nm: NotificationManager
    private lateinit var wm: WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var currentOverlay: View? = null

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
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createChannel()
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
        dismissOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun checkForeground() {
        // Clean up overlay once authentication finished or was dismissed
        if (currentOverlay != null && !lockScreenShowing) {
            dismissOverlay()
        }

        val fg = foregroundPackage() ?: return
        if (fg == packageName) return

        val unlocked = recentlyUnlocked[fg] ?: 0L
        val timeout = manager.getLockTimeout(fg)
        if (System.currentTimeMillis() - unlocked < timeout) return

        if (manager.isAppLocked(fg)) {
            if (!lockScreenShowing && lastLocked != fg) {
                lastLocked = fg
                lockScreenShowing = true
                handler.post { showLockScreen(fg) }
            }
        } else {
            if (lastLocked == fg) lastLocked = null
        }
    }

    private fun showLockScreen(pkg: String) {
        if (currentOverlay != null) return

        // 1. Full-screen overlay — immediately blocks the locked app visually
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_lock, null)
        try {
            val pm = packageManager
            view.findViewById<ImageView>(R.id.ovAppIcon)?.setImageDrawable(pm.getApplicationIcon(pkg))
            view.findViewById<TextView>(R.id.ovAppName)?.text =
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))
        } catch (_: Exception) {}

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )

        try {
            wm.addView(view, params)
            currentOverlay = view
        } catch (e: Exception) {
            lockScreenShowing = false; lastLocked = null; return
        }

        // 2. Launch LockScreenActivity for biometric auth (Activity context required)
        //    SYSTEM_ALERT_WINDOW exempts us from Samsung's background-start restriction
        handler.postDelayed({
            try {
                val intent = Intent(this, LockScreenActivity::class.java).apply {
                    putExtra(LockScreenActivity.EXTRA_PKG, pkg)
                    putExtra(LockScreenActivity.EXTRA_METHOD, manager.getAuthMethod(pkg).name)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
                }
                startActivity(intent)
            } catch (e: Exception) {
                dismissAndGoHome()
            }
        }, 100L)
    }

    fun dismissOverlay() {
        currentOverlay?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
            currentOverlay = null
        }
    }

    private fun dismissAndGoHome() {
        dismissOverlay()
        lockScreenShowing = false; lastLocked = null
        startActivity(Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun foregroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val t = System.currentTimeMillis()
        return usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, t - 5_000, t)
            ?.maxByOrNull { it.lastTimeUsed }?.packageName
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CH, "App Lock Service", NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) }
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
        private const val CH = "app_lock_ch"

        fun markUnlocked(pkg: String) {
            recentlyUnlocked[pkg] = System.currentTimeMillis()
            lockScreenShowing = false; lastLocked = null
        }
        fun onDismissed() { lockScreenShowing = false; lastLocked = null }
    }
}
