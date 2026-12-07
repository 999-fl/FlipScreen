/*
 * ====================================================================
 * Copyright (c) 2021-2023 AbandonedCart.  All rights reserved.
 *
 * See https://github.com/SamSprung/.github/blob/main/LICENSE#L5
 * ====================================================================
 *
 * The license and distribution terms for any publicly available version or
 * derivative of this code cannot be changed.  i.e. this code cannot simply be
 * copied and put under another distribution license
 * [including the GNU Public License.] Content not subject to these terms is
 * subject to to the terms and conditions of the Apache License, Version 2.0.
 */

package com.eightbit.samsprung.drawer

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Filter
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.eightbit.samsprung.R
import com.eightbit.samsprung.settings.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DrawerAppAdapter(
    private var packages: MutableList<ResolveInfo>,
    private val listener: OnAppClickListener,
    private val packageManager: PackageManager,
    private val prefs: SharedPreferences,
    private val isHome: Boolean = false
) : RecyclerView.Adapter<DrawerAppAdapter.AppViewHolder>() {
    private var filter: PackageFilter? = null
    private var filteredData: MutableList<ResolveInfo>
    private val activeHolders = mutableSetOf<AppViewHolder>()
    private var currentQuery = ""

    fun setPackages(packages: MutableList<ResolveInfo>) {
        this.packages = packages
        if (currentQuery.isBlank()) {
            filteredData = packages
            notifyDataSetChanged()
        } else {
            getFilter()?.filter(currentQuery)
        }
    }

    override fun getItemCount(): Int {
        return filteredData.size
    }

    override fun getItemId(i: Int): Long {
        return filteredData[i].labelRes.toLong()
    }

    private fun isGridLayout(): Boolean = if (isHome) {
        prefs.getBoolean(Preferences.prefHomeGrid, true)
    } else {
        prefs.getBoolean(Preferences.prefLayout, true)
    }

    override fun getItemViewType(position: Int): Int = if (isGridLayout()) 1 else 0

    private fun getItem(i: Int): ResolveInfo {
        return filteredData[i]
    }

    init {
        filteredData = packages
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        return if (viewType == 1)
            SimpleGridHolder(parent, listener, packageManager, prefs).apply {
                itemView.setOnClickListener {
                    listener?.onAppClicked(resolveInfo, bindingAdapterPosition)
                }
                itemView.setOnLongClickListener {
                    listener?.onAppLongClicked(resolveInfo, bindingAdapterPosition)
                    true
                }
                iconView.setOnClickListener {
                    listener?.onAppClicked(resolveInfo, bindingAdapterPosition)
                }
                iconView.setOnLongClickListener {
                    listener?.onAppLongClicked(resolveInfo, bindingAdapterPosition)
                    true
                }
            }
        else SimpleViewHolder(parent, listener, packageManager, prefs).apply {
            itemView.setOnClickListener {
                listener?.onAppClicked(resolveInfo, bindingAdapterPosition)
            }
            itemView.setOnLongClickListener {
                listener?.onAppLongClicked(resolveInfo, bindingAdapterPosition)
                true
            }
            iconView.setOnClickListener {
                listener?.onAppClicked(resolveInfo, bindingAdapterPosition)
            }
            iconView.setOnLongClickListener {
                listener?.onAppLongClicked(resolveInfo, bindingAdapterPosition)
                true
            }
        }
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        activeHolders.add(holder)
        holder.bind(getItem(position))
    }

    fun cancelLoads() {
        activeHolders.forEach { it.recycle() }
        activeHolders.clear()
    }

    fun setQuery(query: String) {
        currentQuery = query
        getFilter()?.filter(query)
    }

    private fun getFilter(): PackageFilter? {
        filter = filter ?: PackageFilter()
        return filter
    }

    inner class PackageFilter : Filter() {
        override fun performFiltering(constraint: CharSequence?): FilterResults {
            val query = constraint?.toString() ?: ""
            val filterResults = FilterResults()
            val queryText = query.trim { it <= ' ' }.lowercase()
            if (queryText.isBlank()) {
                filterResults.count = packages.size
                filterResults.values = packages
                return filterResults
            }
            val tempList: MutableList<ResolveInfo> = mutableListOf()
            for (app in packages) {
                val label = try {
                    app.loadLabel(packageManager)
                } catch (_: Exception) {
                    app.activityInfo.name
                }
                if (label.contains(queryText, ignoreCase = true))
                    tempList.add(app)
            }
            filterResults.count = tempList.size
            filterResults.values = tempList
            return filterResults
        }

        @SuppressLint("NotifyDataSetChanged")
        override fun publishResults(charSequence: CharSequence, filterResults: FilterResults) {
            if (charSequence.toString() != currentQuery) return
            if (filteredData === filterResults.values) return
            val results: MutableList<ResolveInfo> = mutableListOf()
            filterResults.values?.let {
                @Suppress("UNCHECKED_CAST") results.addAll(it as Collection<ResolveInfo>)
            }
            filteredData = results
            notifyDataSetChanged()
        }
    }

    abstract class AppViewHolder(
        itemView: View, val listener: OnAppClickListener?,
        private val packageManager: PackageManager,
        private val prefs: SharedPreferences,
        private val isGridItem: Boolean
    ) : RecyclerView.ViewHolder(itemView) {
        lateinit var resolveInfo: ResolveInfo
        val iconView: AppCompatImageView = itemView.findViewById(R.id.widgetItemImage)
        private var textView: TextView? = null
        private var bindJob: Job? = null

        fun bind(resolveInfo: ResolveInfo) {
            bindJob?.cancel()
            this.resolveInfo = resolveInfo
            iconView.setImageDrawable(null)
            textView = itemView.findViewById(R.id.widgetItemText)
            textView?.text = ""
            textView?.isVisible = !isGridItem ||
                prefs.getBoolean(Preferences.prefShowLabels, true)
            textView?.textSize = prefs.getInt(Preferences.prefLabelSize, 12).coerceIn(10, 18)
                .toFloat()
            val iconSize = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                prefs.getInt(Preferences.prefIconSize, 40).coerceIn(24, 48).toFloat(),
                itemView.resources.displayMetrics
            ).toInt()
            iconView.layoutParams = iconView.layoutParams.apply {
                width = iconSize
                height = iconSize
            }
            (iconView.parent as? ViewGroup)?.let { iconContainer ->
                iconContainer.layoutParams = iconContainer.layoutParams.apply {
                    width = iconSize
                    height = iconSize
                }
            }
            if (isGridItem) {
                val spacing = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    prefs.getInt(Preferences.prefGridSpacing, 4).coerceIn(0, 12).toFloat(),
                    itemView.resources.displayMetrics
                ).toInt()
                (itemView.layoutParams as? ViewGroup.MarginLayoutParams)?.setMargins(
                    spacing / 2, spacing / 2, spacing / 2, spacing / 2
                )
            }
            bindJob = CoroutineScope(Dispatchers.IO).launch {
                val icon = try {
                    resolveInfo.loadIcon(packageManager)
                } catch (_: Exception) {
                    null
                }
                val label = try {
                    resolveInfo.loadLabel(packageManager)
                } catch (_: Exception) {
                    resolveInfo.nonLocalizedLabel ?: resolveInfo.activityInfo.name
                }
                withContext(Dispatchers.Main) {
                    if (this@AppViewHolder.resolveInfo == resolveInfo &&
                        bindingAdapterPosition != RecyclerView.NO_POSITION
                    ) {
                        iconView.setImageDrawable(icon)
                        iconView.contentDescription = label
                        textView?.text = label
                    }
                }
            }
        }

        fun recycle() {
            bindJob?.cancel()
            bindJob = null
        }
    }

    internal class SimpleViewHolder(
        parent: ViewGroup,
        listener: OnAppClickListener?,
        packageManager: PackageManager,
        prefs: SharedPreferences
    ) : AppViewHolder(
        LayoutInflater.from(parent.context).inflate(
            R.layout.drawer_apps_card, parent, false
        ), listener, packageManager, prefs, false
    )

    internal class SimpleGridHolder(
        parent: ViewGroup,
        listener: OnAppClickListener?,
        packageManager: PackageManager,
        prefs: SharedPreferences
    ) : AppViewHolder(
        LayoutInflater.from(parent.context).inflate(
            R.layout.drawer_apps_icon, parent, false
        ), listener, packageManager, prefs, true
    )

    override fun onViewRecycled(holder: AppViewHolder) {
        holder.recycle()
        activeHolders.remove(holder)
        super.onViewRecycled(holder)
    }

    interface OnAppClickListener {
        fun onAppClicked(resolveInfo: ResolveInfo, position: Int)
        fun onAppLongClicked(resolveInfo: ResolveInfo, position: Int) {}
    }
}
