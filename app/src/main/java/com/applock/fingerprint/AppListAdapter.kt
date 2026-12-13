package com.applock.fingerprint

import android.view.*
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.switchmaterial.SwitchMaterial

class AppListAdapter(
    private val apps: List<AppInfo>,
    private val manager: AppLockManager,
    private val onToggle: (String, Boolean) -> Unit,
    private val onSettings: (AppInfo) -> Unit
) : RecyclerView.Adapter<AppListAdapter.VH>() {

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.ivAppIcon)
        val name: TextView = v.findViewById(R.id.tvAppName)
        val pkg: TextView = v.findViewById(R.id.tvPackageName)
        val toggle: SwitchMaterial = v.findViewById(R.id.switchLock)
    }

    override fun onCreateViewHolder(p: ViewGroup, t: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_app, p, false))

    override fun onBindViewHolder(h: VH, pos: Int) {
        val app = apps[pos]
        h.icon.setImageDrawable(app.icon)
        h.name.text = app.name
        h.pkg.text = app.packageName

        h.toggle.setOnCheckedChangeListener(null)
        h.toggle.isChecked = manager.isAppLocked(app.packageName)
        h.toggle.setOnCheckedChangeListener { _, v -> onToggle(app.packageName, v) }

        h.itemView.setOnClickListener { onSettings(app) }
    }

    override fun getItemCount() = apps.size
}
