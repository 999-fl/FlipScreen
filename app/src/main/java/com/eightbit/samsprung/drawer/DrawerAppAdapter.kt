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

import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Filter
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.eightbit.samsprung.R
import com.eightbit.samsprung.settings.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DrawerAppAdapter(
    packages: MutableList<ResolveInfo>,
    private val listener: OnAppClickListener,
    private val packageManager: PackageManager,
    private val prefs: SharedPreferences,
    private val isHome: Boolean = false
) : RecyclerView.Adapter<DrawerAppAdapter.AppViewHolder>() {
    private var packages: List<ResolveInfo> = packages.toList()
    private val differ = AsyncListDiffer(this, DIFF_CALLBACK)
    private var filter: PackageFilter? = null
    private val activeHolders = mutableSetOf<AppViewHolder>()
    private var currentQuery = ""

    fun setPackages(packages: MutableList<ResolveInfo>) {
        this.packages = packages.toList()
        if (currentQuery.isBlank()) {
            differ.submitList(this.packages)
        } else {
            getFilter()?.filter(currentQuery)
        }
    }

    override fun getItemCount(): Int {
        return differ.currentList.size
    }

    override fun getItemId(i: Int): Long {
        val app = differ.currentList[i]
        return "${app.activityInfo.packageName}/${app.activityInfo.name}".hashCode().toLong()
    }

    private fun isGridLayout(): Boolean = if (isHome) {
        prefs.getBoolean(Preferences.prefHomeGrid, true)
    } else {
        prefs.getBoolean(Preferences.prefLayout, true)
    }

    override fun getItemViewType(position: Int): Int = if (isGridLayout()) 1 else 0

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
        holder.bind(differ.currentList[position])
    }

    fun cancelLoads() {
        activeHolders.forEach { it.recycle() }
        activeHolders.clear()
    }

    fun setQuery(query: String) {
        currentQuery = query
        getFilter()?.filter(query)
    }

    fun reloadPackageIcons(packageName: String) {
        invalidatePackageIcons(packageName)
        differ.currentList.forEachIndexed { index, app ->
            if (app.activityInfo.packageName == packageName) notifyItemChanged(index)
        }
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
            val source = packages
            if (queryText.isBlank()) {
                filterResults.count = source.size
                filterResults.values = source
                return filterResults
            }
            val tempList: MutableList<ResolveInfo> = mutableListOf()
            for (app in source) {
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

        override fun publishResults(charSequence: CharSequence, filterResults: FilterResults) {
            if (charSequence.toString() != currentQuery) return
            val results = mutableListOf<ResolveInfo>()
            filterResults.values?.let {
                @Suppress("UNCHECKED_CAST") results.addAll(it as Collection<ResolveInfo>)
            }
            differ.submitList(results)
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
                val iconKey = "${resolveInfo.activityInfo.packageName}/${resolveInfo.activityInfo.name}"
                val icon = try {
                    iconCache.get(iconKey)?.newDrawable()?.mutate()
                        ?: resolveInfo.loadIcon(packageManager).also { drawable ->
                            drawable.constantState?.let { iconCache.put(iconKey, it) }
                        }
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

    private companion object {
        val iconCache = LruCache<String, Drawable.ConstantState>(128)

        fun invalidatePackageIcons(packageName: String?) {
            if (packageName == null) {
                iconCache.evictAll()
            } else {
                iconCache.snapshot().keys
                    .filter { it.startsWith("$packageName/") }
                    .forEach(iconCache::remove)
            }
        }

        val DIFF_CALLBACK = object : DiffUtil.ItemCallback<ResolveInfo>() {
            override fun areItemsTheSame(oldItem: ResolveInfo, newItem: ResolveInfo): Boolean =
                oldItem.activityInfo.packageName == newItem.activityInfo.packageName &&
                    oldItem.activityInfo.name == newItem.activityInfo.name

            override fun areContentsTheSame(oldItem: ResolveInfo, newItem: ResolveInfo): Boolean =
                oldItem.labelRes == newItem.labelRes &&
                    oldItem.icon == newItem.icon &&
                    oldItem.activityInfo.enabled == newItem.activityInfo.enabled
        }
    }
}
