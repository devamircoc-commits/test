package com.applock.fingerprint
import android.content.Context

class AppLockManager(context: Context) {
    private val prefs = context.getSharedPreferences("app_lock_prefs", Context.MODE_PRIVATE)

    enum class AuthMethod(val label: String) {
        FINGERPRINT_AND_PIN("Fingerprint + PIN fallback"),
        FINGERPRINT_ONLY("Fingerprint only"),
        PIN_ONLY("Device PIN / Pattern only")
    }

    fun lockApp(pkg: String) = saveSet(getLockedApps().toMutableSet().also { it.add(pkg) })
    fun unlockApp(pkg: String) = saveSet(getLockedApps().toMutableSet().also { it.remove(pkg) })
    fun isAppLocked(pkg: String) = getLockedApps().contains(pkg)
    fun getLockedApps(): Set<String> = prefs.getStringSet(KEY_LOCKED, emptySet()) ?: emptySet()
    private fun saveSet(s: Set<String>) = prefs.edit().putStringSet(KEY_LOCKED, s).apply()

    fun getAuthMethod(pkg: String): AuthMethod = runCatching {
        AuthMethod.valueOf(prefs.getString("${KEY_AUTH}_$pkg", AuthMethod.FINGERPRINT_AND_PIN.name)!!)
    }.getOrDefault(AuthMethod.FINGERPRINT_AND_PIN)
    fun setAuthMethod(pkg: String, m: AuthMethod) = prefs.edit().putString("${KEY_AUTH}_$pkg", m.name).apply()

    fun getLockTimeout(pkg: String): Long = prefs.getLong("${KEY_TIMEOUT}_$pkg", 20_000L)
    fun setLockTimeout(pkg: String, ms: Long) = prefs.edit().putLong("${KEY_TIMEOUT}_$pkg", ms).apply()

    companion object {
        private const val KEY_LOCKED = "locked_apps"
        private const val KEY_AUTH = "auth_method"
        private const val KEY_TIMEOUT = "lock_timeout"
        val TIMEOUT_OPTIONS = linkedMapOf(
            "Lock immediately" to 0L,
            "After 20 seconds" to 20_000L,
            "After 1 minute" to 60_000L,
            "After 5 minutes" to 300_000L,
            "After 30 minutes" to 1_800_000L
        )
    }
}
