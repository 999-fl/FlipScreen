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
import android.app.SearchManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.eightbit.content.ScaledContext
import com.eightbit.io.Debug
import com.eightbit.pm.PackageRetriever
import com.eightbit.samsprung.R
import com.eightbit.samsprung.SamSprungOverlay
import com.eightbit.samsprung.settings.Preferences
import com.eightbit.view.OnSwipeTouchListener
import com.eightbit.widget.RecyclerViewTouch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppDrawerFragment : Fragment(), DrawerAppAdapter.OnAppClickListener {

    private val Number.toPx get() = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, this.toFloat(),
        ScaledContext(requireActivity()).cover().resources.displayMetrics
    )

    private val prefs: SharedPreferences by lazy {
        requireActivity().getSharedPreferences(Preferences.prefsValue, Service.MODE_PRIVATE)
    }
    private val launcherManager: LauncherManager by lazy {
        LauncherManager(requireActivity() as SamSprungOverlay)
    }

    private lateinit var launcherView: RecyclerView
    private var packReceiver: BroadcastReceiver? = null
    private var packageLoadJob: Job? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(
            R.layout.fragment_drawer, container, false
        ) as ViewGroup
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        launcherView = view.findViewById<RecyclerView>(R.id.appsList).apply {
            adapter = DrawerAppAdapter(
                mutableListOf(),
                this@AppDrawerFragment, requireActivity().packageManager, prefs
            )
        }
        refreshPackages()

        val activity = requireActivity() as SamSprungOverlay
        activity.getSearchView()?.apply {
            launcherView.updatePadding(bottom = 64)
            isSubmitButtonEnabled = false
            setIconifiedByDefault(true)
            findViewById<LinearLayout>(R.id.search_bar)?.run {
                this.layoutParams = this.layoutParams.apply {
                    height = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        20f, resources.displayMetrics).toInt()
                }
            }
            with (requireActivity().getSystemService(Context.SEARCH_SERVICE) as SearchManager) {
                setSearchableInfo(getSearchableInfo(requireActivity().componentName))
            }
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String): Boolean {
                    val adapter = launcherView.adapter as DrawerAppAdapter
                    adapter.setQuery(query)
                    return false
                }

                override fun onQueryTextChange(query: String): Boolean {
                    if (query.isEmpty()) isIconified = true
                    val adapter = launcherView.adapter as DrawerAppAdapter
                    adapter.setQuery(query)
                    return true
                }
            })
        } ?: requireActivity().findViewById<SearchView>(R.id.package_search).let {
            launcherView.updatePadding(bottom = 30)
            it.isGone = true
        }

        RecyclerViewTouch(launcherView).setSwipeCallback(ItemTouchHelper.DOWN,
            object: RecyclerViewTouch.SwipeCallback {
            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                if (direction == ItemTouchHelper.DOWN) {
                    onSwipeClosed(launcherView)
                }
            }
        })

        launcherView.setOnTouchListener(object : OnSwipeTouchListener(requireActivity()) {
            override fun onSwipeBottom() : Boolean {
                onSwipeClosed(launcherView)
                return false
            }
        })

        packReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent) {
                refreshPackages()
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
                requireActivity(), packReceiver, it, ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun refreshPackages() {
        packageLoadJob?.cancel()
        packageLoadJob = viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext().applicationContext
            val packages = withContext(Dispatchers.IO) {
                PackageRetriever(context).getFilteredPackageList()
            }
            if (!isAdded || view == null) return@launch
            (launcherView.adapter as DrawerAppAdapter).apply {
                setPackages(packages)
                notifyDataSetChanged()
            }
        }
    }

    private fun onSwipeClosed(recyclerView: RecyclerView) {
        if (recyclerView.layoutManager is LinearLayoutManager) {
            val manager = recyclerView.layoutManager as LinearLayoutManager
            if (manager.itemCount == 0 || manager.findFirstVisibleItemPosition() == 0) {
                val activity = requireActivity() as SamSprungOverlay
                activity.showHomePage()
            }
        }
        if (recyclerView.layoutManager is GridLayoutManager) {
            val manager = recyclerView.layoutManager as GridLayoutManager
            if (manager.itemCount == 0 || manager.findFirstVisibleItemPosition() == 0) {
                val activity = requireActivity() as SamSprungOverlay
                activity.showHomePage()
            }
        }
    }

    private fun getColumnCount(): Int {
        val columnDefault = if (Debug.isOppoDevice) 3 else 6
        val columns = prefs.getInt(Preferences.prefLength, columnDefault)
        return if (columns < columnDefault) {
            columns
        } else {
            (requireActivity().windowManager.currentWindowMetrics
                .bounds.width() / 92.toPx + 0.5).toInt()
            // drawer_apps_icon: width - 48, margin - 4, scale - 1.5
        }
    }

    override fun onAppClicked(resolveInfo: ResolveInfo, position: Int) {
        launcherManager.launchResolveInfo(resolveInfo)
        if (this::launcherView.isInitialized) refreshPackages()
    }

    override fun onAppLongClicked(resolveInfo: ResolveInfo, position: Int) {
        val favorites = prefs.getStringSet(Preferences.prefFavorites, emptySet())
            .orEmpty().toMutableSet()
        val packageName = resolveInfo.activityInfo.packageName
        val added = favorites.add(packageName)
        if (!added) {
            favorites.remove(packageName)
        }
        prefs.edit().putStringSet(Preferences.prefFavorites, favorites).apply()
        val packageManager = requireActivity().packageManager
        viewLifecycleOwner.lifecycleScope.launch {
            val label = withContext(Dispatchers.IO) {
                try {
                    resolveInfo.loadLabel(packageManager)
                } catch (_: Exception) {
                    packageName
                }
            }
            val message = getString(
                if (added) R.string.favorite_added else R.string.favorite_removed, label
            )
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        while (launcherView.itemDecorationCount > 0) {
            launcherView.removeItemDecorationAt(0)
        }
        if (prefs.getBoolean(Preferences.prefLayout, true)) {
            launcherView.layoutManager = GridLayoutManager(activity, getColumnCount())
        } else {
            launcherView.layoutManager = LinearLayoutManager(activity)
            launcherView.addItemDecoration(DividerItemDecoration(activity,
                DividerItemDecoration.VERTICAL))
        }
        refreshPackages()
    }

    override fun onDestroyView() {
        packageLoadJob?.cancel()
        packageLoadJob = null
        (launcherView.adapter as? DrawerAppAdapter)?.cancelLoads()
        try { requireActivity().unregisterReceiver(packReceiver) } catch (_: Exception) { }
        super.onDestroyView()
    }
}
