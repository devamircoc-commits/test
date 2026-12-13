package com.applock.fingerprint

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.applock.fingerprint.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var manager: AppLockManager
    private var adapter: AppListAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        manager = AppLockManager(this)

        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        loadApps()

        binding.switchService.isChecked = AppLockService.isRunning
        binding.switchService.setOnCheckedChangeListener { _, on ->
            if (on && !hasPermissions()) { binding.switchService.isChecked = false; askPermissions(); return@setOnCheckedChangeListener }
            if (on) startLockService() else stopLockService()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    override fun onResume() {
        super.onResume()
        binding.switchService.isChecked = AppLockService.isRunning
        binding.tvPermissionWarning.text = if (!hasPermissions()) {
            binding.tvPermissionWarning.setOnClickListener { askPermissions() }
            if (!hasUsageStats()) "⚠ Usage Access permission missing — tap to fix"
            else "⚠ Draw Over Apps permission missing — tap to fix"
        } else ""
    }

    private fun loadApps() {
        val pm = packageManager
        // Show ALL apps that have a launcher icon — includes Samsung Gallery, Camera, etc.
        val apps = pm.getInstalledPackages(PackageManager.GET_META_DATA)
            .filter { pkgInfo ->
                pkgInfo.packageName != packageName &&
                pm.getLaunchIntentForPackage(pkgInfo.packageName) != null
            }
            .map { pkgInfo ->
                val appInfo = pkgInfo.applicationInfo
                AppInfo(
                    pm.getApplicationLabel(appInfo).toString(),
                    pkgInfo.packageName,
                    pm.getApplicationIcon(pkgInfo.packageName)
                )
            }
            .sortedBy { it.name.lowercase() }

        adapter = AppListAdapter(apps, manager,
            onToggle = { pkg, locked -> if (locked) manager.lockApp(pkg) else manager.unlockApp(pkg) },
            onSettings = { app -> AppSettingsDialog.show(this, app, manager) { adapter?.notifyDataSetChanged() } }
        )
        binding.recyclerView.adapter = adapter
    }

    private fun hasPermissions() = hasUsageStats() && hasOverlay()
    private fun hasUsageStats(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        else
            @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }
    private fun hasOverlay() = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun askPermissions() {
        if (!hasUsageStats()) {
            AlertDialog.Builder(this)
                .setTitle("Usage Access Required")
                .setMessage("App Lock needs 'Usage Access' to detect which app is open.\n\nTap OK → find 'App Locker' → enable it.")
                .setPositiveButton("Open Settings") { _, _ -> startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                .setNegativeButton("Cancel", null).show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("Draw Over Apps Required")
                .setMessage("App Lock needs 'Display over other apps' to show the lock screen.\n\nTap OK → enable it for App Locker.")
                .setPositiveButton("Open Settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("Cancel", null).show()
        }
    }

    private fun startLockService() {
        val i = Intent(this, AppLockService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(i) else startService(i)
        Toast.makeText(this, "App Lock started ✓", Toast.LENGTH_SHORT).show()
    }

    private fun stopLockService() {
        stopService(Intent(this, AppLockService::class.java))
        Toast.makeText(this, "App Lock stopped", Toast.LENGTH_SHORT).show()
    }
}
