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

package com.eightbit.samsprung.settings

import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageView
import androidx.recyclerview.widget.RecyclerView
import com.eightbit.samsprung.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.fastscroll.PopupTextProvider

class FilteredAppsAdapter(
    private val pacMan: PackageManager,
    private var packages: MutableList<ResolveInfo>,
    private val prefs: SharedPreferences
) : RecyclerView.Adapter<FilteredAppsAdapter.HideViewHolder>(), PopupTextProvider {

    fun setPackages(packages: MutableList<ResolveInfo>) {
        this.packages = packages
    }

    override fun getItemCount(): Int {
        return packages.size
    }

    override fun getItemId(i: Int): Long {
        return packages[i].labelRes.toLong()
    }

    private fun getItem(i: Int): ResolveInfo {
        return packages[i]
    }

    override fun getItemViewType(position: Int): Int {
        return position
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HideViewHolder {
        return SimpleViewHolder(parent, pacMan, prefs)
    }

    override fun getPopupText(view: View, position: Int) : CharSequence {
        if (position >= packages.size) return "?"
        val item = packages[position]
        val label: CharSequence? = try {
            item.loadLabel(pacMan)
        } catch (_: Exception) {
            try {
                item.nonLocalizedLabel
            } catch (_: Exception) {
                null
            }
        }
        return if (label.isNullOrEmpty()) "?" else label[0].uppercase()
    }

    override fun onBindViewHolder(holder: HideViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    override fun onViewRecycled(holder: HideViewHolder) {
        holder.recycle()
        super.onViewRecycled(holder)
    }

    abstract class HideViewHolder(
        itemView: View,
        private val packageManager: PackageManager,
        private val prefs: SharedPreferences
    ) : RecyclerView.ViewHolder(itemView) {
        private lateinit var application: ResolveInfo
        private var bindJob: Job? = null

        fun bind(appInfo: ResolveInfo) {
            bindJob?.cancel()
            this.application = appInfo
            val detailView = itemView.findViewById<LinearLayout>(R.id.hiddenItemContainer)

            bindJob = CoroutineScope(Dispatchers.IO).launch {
                val label: CharSequence? = try {
                    appInfo.loadLabel(packageManager)
                } catch (_: Exception) {
                    try {
                        appInfo.nonLocalizedLabel
                    } catch (_: Exception) {
                        null
                    }
                }
                val appName = if (label.isNullOrEmpty()) "?" else label
                val icon = try {
                    appInfo.loadIcon(packageManager)
                } catch (_: Exception) {
                    null
                }

                withContext(Dispatchers.Main) {
                    if (application === appInfo &&
                        bindingAdapterPosition != RecyclerView.NO_POSITION
                    ) {
                        detailView.findViewById<AppCompatImageView>(
                            R.id.hiddenItemImage).setImageDrawable(icon)
                        detailView.findViewById<TextView>(R.id.hiddenItemText).text = appName
                        detailView.findViewById<Switch>(R.id.hiddenItemSwitch)
                            .contentDescription = itemView.context.getString(
                                R.string.app_visibility_for, appName
                            )
                        detailView.findViewById<Switch>(R.id.favoriteItemSwitch)
                            .contentDescription = itemView.context.getString(
                                R.string.manage_favourite_for, appName
                            )
                    }
                }
            }

            val hideSwitch = detailView.findViewById<Switch>(R.id.hiddenItemSwitch)
            val packageName = application.activityInfo.packageName
            val hiddenPackages = prefs.getStringSet(Preferences.prefHidden, emptySet())
                .orEmpty()
            hideSwitch.setOnCheckedChangeListener(null)
            hideSwitch.isChecked = packageName !in hiddenPackages
            hideSwitch.contentDescription = itemView.context.getString(
                R.string.app_visibility_for, packageName
            )
            hideSwitch.setOnCheckedChangeListener { _, isVisible ->
                val updatedHidden = prefs.getStringSet(Preferences.prefHidden, emptySet())
                    .orEmpty().toMutableSet()
                if (isVisible) updatedHidden.remove(packageName) else updatedHidden.add(packageName)
                prefs.edit().putStringSet(Preferences.prefHidden, updatedHidden).apply()
            }

            val favoriteSwitch = detailView.findViewById<Switch>(R.id.favoriteItemSwitch)
            val favorites = prefs.getStringSet(Preferences.prefFavorites, emptySet()).orEmpty()
            favoriteSwitch.setOnCheckedChangeListener(null)
            favoriteSwitch.isChecked = packageName in favorites
            favoriteSwitch.contentDescription = itemView.context.getString(
                R.string.manage_favourite_for, packageName
            )
            favoriteSwitch.setOnCheckedChangeListener { _, isFavorite ->
                val updatedFavorites = prefs.getStringSet(Preferences.prefFavorites, emptySet())
                    .orEmpty().toMutableSet()
                if (isFavorite) updatedFavorites.add(packageName)
                else updatedFavorites.remove(packageName)
                prefs.edit().putStringSet(Preferences.prefFavorites, updatedFavorites).apply()
            }
        }

        fun recycle() {
            bindJob?.cancel()
            bindJob = null
        }
    }

    internal class SimpleViewHolder(
        parent: ViewGroup,
        packageManager: PackageManager,
        prefs: SharedPreferences
    ) : HideViewHolder(
        LayoutInflater.from(parent.context).inflate(
            R.layout.filtered_apps_item, parent, false
        ), packageManager, prefs
    )
}
