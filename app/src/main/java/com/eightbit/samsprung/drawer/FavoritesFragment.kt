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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.eightbit.samsprung.R
import com.eightbit.samsprung.SamSprungOverlay
import com.eightbit.samsprung.settings.Preferences
import com.eightbit.view.OnSwipeTouchListener
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FavoritesFragment : Fragment(), DrawerAppAdapter.OnAppClickListener {

    private val prefs: SharedPreferences by lazy {
        requireActivity().getSharedPreferences(Preferences.prefsValue, Context.MODE_PRIVATE)
    }

    private lateinit var appsView: RecyclerView
    private lateinit var emptyView: TextView
    private var packageReceiver: BroadcastReceiver? = null
    private var packageLoadJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_favorites, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        appsView = view.findViewById(R.id.favorite_apps)
        emptyView = view.findViewById(R.id.favorite_empty)
        appsView.adapter = DrawerAppAdapter(
            mutableListOf(), this, requireActivity().packageManager, prefs, isHome = true
        )
        viewLifecycleOwner.lifecycleScope.launch {
            LauncherAppCatalog.packagesFlow.collect { packages ->
                if (packages != null && isAdded) {
                    showFavorites(packages)
                }
            }
        }
        val openDrawerOnSwipe = object : OnSwipeTouchListener(requireContext()) {
            override fun onSwipeTop(): Boolean {
                (activity as? SamSprungOverlay)?.showAppDrawerPage()
                return true
            }
        }
        view.findViewById<View>(R.id.favorites_header).setOnTouchListener(openDrawerOnSwipe)
        emptyView.setOnTouchListener(openDrawerOnSwipe)

        packageReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent) {
                if (intent.action != Intent.ACTION_PACKAGE_REMOVED &&
                    intent.action != Intent.ACTION_PACKAGE_FULLY_REMOVED
                ) {
                    intent.data?.schemeSpecificPart?.let {
                        (appsView.adapter as DrawerAppAdapter).reloadPackageIcons(it)
                    }
                }
                if ((intent.action == Intent.ACTION_PACKAGE_REMOVED &&
                        !intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) ||
                    intent.action == Intent.ACTION_PACKAGE_FULLY_REMOVED
                ) {
                    intent.data?.schemeSpecificPart?.let { packageName ->
                        val favorites = prefs.getStringSet(Preferences.prefFavorites, emptySet())
                            .orEmpty().toMutableSet()
                        if (favorites.remove(packageName)) {
                            prefs.edit().putStringSet(Preferences.prefFavorites, favorites).apply()
                        }
                    }
                }
                refreshFavorites(refresh = true)
            }
        }
        IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_FULLY_REMOVED)
            addDataScheme("package")
        }.also {
            ContextCompat.registerReceiver(
                requireActivity(), packageReceiver, it, ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        refreshFavorites()
    }

    private fun refreshFavorites(refresh: Boolean = false) {
        packageLoadJob?.cancel()
        packageLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext().applicationContext
            val packages = LauncherAppCatalog.getPackages(context, refresh)
            showFavorites(packages)
        }
    }

    private suspend fun showFavorites(packages: List<ResolveInfo>) {
        if (!isAdded || view == null) return
        val favorites = prefs.getStringSet(Preferences.prefFavorites, emptySet()).orEmpty()
        val favoritePackages = withContext(Dispatchers.Default) {
            packages.filter {
                it.activityInfo.packageName in favorites
            }.distinctBy { it.activityInfo.packageName }
        }
        (appsView.adapter as DrawerAppAdapter).setPackages(favoritePackages.toMutableList())
        emptyView.isGone = favoritePackages.isNotEmpty()
        appsView.isGone = favoritePackages.isEmpty()
    }

    override fun onAppClicked(resolveInfo: ResolveInfo, position: Int) {
        LauncherManager(requireActivity() as SamSprungOverlay).launchResolveInfo(resolveInfo)
    }

    override fun onAppLongClicked(resolveInfo: ResolveInfo, position: Int) {
        val favorites = prefs.getStringSet(Preferences.prefFavorites, emptySet())
            .orEmpty().toMutableSet()
        favorites.remove(resolveInfo.activityInfo.packageName)
        prefs.edit().putStringSet(Preferences.prefFavorites, favorites).apply()
        val packageManager = requireActivity().packageManager
        viewLifecycleOwner.lifecycleScope.launch {
            val label = withContext(Dispatchers.IO) {
                try {
                    resolveInfo.loadLabel(packageManager)
                } catch (_: Exception) {
                    resolveInfo.activityInfo.packageName
                }
            }
            Toast.makeText(
                requireContext(), getString(R.string.favorite_removed, label), Toast.LENGTH_SHORT
            ).show()
        }
        refreshFavorites()
    }

    override fun onResume() {
        super.onResume()
        appsView.layoutManager = if (prefs.getBoolean(Preferences.prefHomeGrid, true)) {
            GridLayoutManager(requireContext(), prefs.getInt(Preferences.prefHomeColumns, 3))
        } else {
            LinearLayoutManager(requireContext())
        }
        refreshFavorites()
    }

    override fun onDestroyView() {
        packageLoadJob?.cancel()
        packageLoadJob = null
        (appsView.adapter as? DrawerAppAdapter)?.cancelLoads()
        try {
            requireActivity().unregisterReceiver(packageReceiver)
        } catch (_: Exception) { }
        super.onDestroyView()
    }
}
