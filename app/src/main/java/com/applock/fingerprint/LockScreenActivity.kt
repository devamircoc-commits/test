package com.applock.fingerprint

import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

class LockScreenActivity : AppCompatActivity() {

    private lateinit var lockedPkg: String
    private lateinit var authMethod: AppLockManager.AuthMethod
    private var promptShowing = false
    private var success = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_lock_screen)
        lockedPkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }
        authMethod = runCatching {
            AppLockManager.AuthMethod.valueOf(intent.getStringExtra(EXTRA_METHOD) ?: "")
        }.getOrDefault(AppLockManager.AuthMethod.FINGERPRINT_AND_PIN)
        populateAppInfo()
        setupAndShowPrompt()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Update pkg if a new lock request arrives
        intent.getStringExtra(EXTRA_PKG)?.let { lockedPkg = it }
        intent.getStringExtra(EXTRA_METHOD)?.let {
            authMethod = runCatching { AppLockManager.AuthMethod.valueOf(it) }
                .getOrDefault(AppLockManager.AuthMethod.FINGERPRINT_AND_PIN)
        }
        populateAppInfo()
        if (!promptShowing && !success) setupAndShowPrompt()
    }

    override fun onResume() {
        super.onResume()
        if (!promptShowing && !success) setupAndShowPrompt()
    }

    override fun onStop() {
        super.onStop()
        if (!success) AppLockService.onDismissed()
    }

    @Deprecated("Deprecated")
    override fun onBackPressed() = goHome()

    private fun populateAppInfo() {
        try {
            val pm = packageManager
            val info = pm.getApplicationInfo(lockedPkg, 0)
            findViewById<ImageView>(R.id.ivAppIcon).setImageDrawable(pm.getApplicationIcon(lockedPkg))
            findViewById<TextView>(R.id.tvAppName).text = pm.getApplicationLabel(info)
        } catch (_: Exception) {}
    }

    private fun setupAndShowPrompt() {
        promptShowing = true
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) {
                promptShowing = false; success = true
                AppLockService.markUnlocked(lockedPkg)
                AppLockService.cancelLockNotif(this@LockScreenActivity)
                finish()
            }
            override fun onAuthenticationFailed() {
                Toast.makeText(this@LockScreenActivity, "Not recognized, try again", Toast.LENGTH_SHORT).show()
            }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                promptShowing = false
                when (code) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED -> goHome()
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_HW_NOT_PRESENT -> {
                        Toast.makeText(this@LockScreenActivity, "Fingerprint unavailable: $msg", Toast.LENGTH_LONG).show()
                        goHome()
                    }
                    else -> Toast.makeText(this@LockScreenActivity, msg, Toast.LENGTH_SHORT).show()
                }
            }
        })

        val allowed = when (authMethod) {
            AppLockManager.AuthMethod.FINGERPRINT_ONLY ->
                BiometricManager.Authenticators.BIOMETRIC_STRONG
            AppLockManager.AuthMethod.PIN_ONLY ->
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            AppLockManager.AuthMethod.FINGERPRINT_AND_PIN ->
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("App Locked")
            .setSubtitle("Authenticate to continue")
            .setAllowedAuthenticators(allowed)
            .apply {
                if (authMethod == AppLockManager.AuthMethod.FINGERPRINT_ONLY)
                    setNegativeButtonText("Go Home")
            }.build()

        prompt.authenticate(info)
    }

    private fun goHome() {
        AppLockService.onDismissed()
        AppLockService.cancelLockNotif(this)
        startActivity(Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        })
        finish()
    }

    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_METHOD = "auth_method"
    }
}
