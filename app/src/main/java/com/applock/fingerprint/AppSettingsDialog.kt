package com.applock.fingerprint

import android.content.Context
import android.view.LayoutInflater
import android.widget.*
import com.applock.fingerprint.databinding.DialogAppSettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object AppSettingsDialog {

    fun show(
        context: Context,
        app: AppInfo,
        manager: AppLockManager,
        onChanged: () -> Unit
    ) {
        val binding = DialogAppSettingsBinding.inflate(LayoutInflater.from(context))

        // Header
        binding.ivDialogIcon.setImageDrawable(app.icon)
        binding.tvDialogAppName.text = app.name
        binding.tvDialogPackage.text = app.packageName

        val isLocked = manager.isAppLocked(app.packageName)
        binding.switchDialogLock.isChecked = isLocked
        binding.groupLockOptions.visibility = if (isLocked) android.view.View.VISIBLE else android.view.View.GONE

        binding.switchDialogLock.setOnCheckedChangeListener { _, checked ->
            binding.groupLockOptions.visibility = if (checked) android.view.View.VISIBLE else android.view.View.GONE
            if (checked) manager.lockApp(app.packageName) else manager.unlockApp(app.packageName)
            onChanged()
        }

        // Auth method radio buttons
        when (manager.getAuthMethod(app.packageName)) {
            AppLockManager.AuthMethod.FINGERPRINT_AND_PIN -> binding.rbFingerprintPin.isChecked = true
            AppLockManager.AuthMethod.FINGERPRINT_ONLY    -> binding.rbFingerprintOnly.isChecked = true
            AppLockManager.AuthMethod.PIN_ONLY            -> binding.rbPinOnly.isChecked = true
        }

        binding.rgAuthMethod.setOnCheckedChangeListener { _, id ->
            val method = when (id) {
                R.id.rbFingerprintOnly -> AppLockManager.AuthMethod.FINGERPRINT_ONLY
                R.id.rbPinOnly         -> AppLockManager.AuthMethod.PIN_ONLY
                else                   -> AppLockManager.AuthMethod.FINGERPRINT_AND_PIN
            }
            manager.setAuthMethod(app.packageName, method)
        }

        // Timeout spinner
        val labels = AppLockManager.TIMEOUT_OPTIONS.keys.toList()
        val values = AppLockManager.TIMEOUT_OPTIONS.values.toList()
        binding.spinnerTimeout.adapter =
            ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, labels)

        val cur = manager.getLockTimeout(app.packageName)
        binding.spinnerTimeout.setSelection(values.indexOfFirst { it == cur }.coerceAtLeast(0))
        binding.spinnerTimeout.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>, v: android.view.View?, pos: Int, id: Long) {
                manager.setLockTimeout(app.packageName, values[pos])
            }
            override fun onNothingSelected(p: AdapterView<*>) {}
        }

        MaterialAlertDialogBuilder(context)
            .setView(binding.root)
            .setPositiveButton("Done", null)
            .show()
    }
}
