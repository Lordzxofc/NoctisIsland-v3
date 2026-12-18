package com.lord.noctisisland.ui

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.lord.noctisisland.R

data class AppRow(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    var notifAllowed: Boolean,
    var hideInApp: Boolean
)

class AppFilterAdapter(
    private val onNotifToggle: (packageName: String, allowed: Boolean) -> Unit,
    private val onHideToggle: (packageName: String, hidden: Boolean) -> Unit
) : RecyclerView.Adapter<AppFilterAdapter.VH>() {

    private var allItems: List<AppRow> = emptyList()
    private var filtered: List<AppRow> = emptyList()
    private var currentQuery: String = ""

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivIcon: ImageView = view.findViewById(R.id.ivAppIcon)
        val tvName: TextView = view.findViewById(R.id.tvAppName)
        val tvPkg: TextView = view.findViewById(R.id.tvAppPkg)
        val cbNotif: CheckBox = view.findViewById(R.id.cbNotifAllowed)
        val cbHide: CheckBox = view.findViewById(R.id.cbHideInApp)
    }

    fun submitList(items: List<AppRow>) {
        allItems = items
        applyFilter(currentQuery)
    }

    fun applyFilter(query: String) {
        currentQuery = query.trim().lowercase()
        filtered = if (currentQuery.isEmpty()) {
            allItems
        } else {
            allItems.filter {
                it.label.lowercase().contains(currentQuery) ||
                    it.packageName.lowercase().contains(currentQuery)
            }
        }
        notifyDataSetChanged()
    }

    fun filteredCount(): Int = filtered.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_filter, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = filtered[position]
        holder.ivIcon.setImageDrawable(item.icon)
        holder.tvName.text = item.label
        holder.tvPkg.text = item.packageName

        holder.cbNotif.setOnCheckedChangeListener(null)
        holder.cbHide.setOnCheckedChangeListener(null)

        holder.cbNotif.isChecked = item.notifAllowed
        holder.cbHide.isChecked = item.hideInApp

        holder.cbNotif.setOnCheckedChangeListener { _, isChecked ->
            item.notifAllowed = isChecked
            onNotifToggle(item.packageName, isChecked)
        }
        holder.cbHide.setOnCheckedChangeListener { _, isChecked ->
            item.hideInApp = isChecked
            onHideToggle(item.packageName, isChecked)
        }
    }

    override fun getItemCount(): Int = filtered.size
}
