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

import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter

class CoverStateAdapter(fragmentActivity: AppCompatActivity) : FragmentStateAdapter(fragmentActivity) {
    private val mFragments: ArrayList<PanelViewFragment> = arrayListOf()
    private val mFragmentIDs: ArrayList<Int> = arrayListOf()
    private val home = FavoritesFragment()
    private val noticeList = NotificationFragment()
    private val appDrawer = AppDrawerFragment()

    fun addFragment() : Int {
        val fragment = PanelViewFragment()
        val position = mFragmentIDs.size + FIRST_PANEL_PAGE
        mFragments.add(fragment)
        notifyItemInserted(position)
        mFragmentIDs.add(position)
        return position
    }

    fun removeFragment(fragmentID: Int) {
        val position = fragmentID - FIRST_PANEL_PAGE
        mFragments.removeAt(position)
        mFragmentIDs.removeAt(position)
        mFragments.trimToSize()
        mFragmentIDs.trimToSize()
        notifyItemRemoved(fragmentID)
    }

    fun getFragment(fragmentID: Int) : PanelViewFragment {
        return mFragments[fragmentID - FIRST_PANEL_PAGE]
    }

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            HOME_PAGE -> home
            NOTIFICATIONS_PAGE -> noticeList
            APP_DRAWER_PAGE -> appDrawer
            else -> mFragments[position - FIRST_PANEL_PAGE]
        }
    }

    override fun getItemId(position: Int): Long {
        return if (position < FIRST_PANEL_PAGE) position.toLong()
        else mFragmentIDs[position - FIRST_PANEL_PAGE].toLong()
    }

    override fun getItemCount(): Int {
        return mFragmentIDs.size + FIRST_PANEL_PAGE
    }

    override fun containsItem(itemId: Long): Boolean {
        return itemId in HOME_PAGE.toLong()..APP_DRAWER_PAGE.toLong() ||
                mFragmentIDs.contains(itemId.toInt())
    }

    companion object {
        const val HOME_PAGE = 0
        const val NOTIFICATIONS_PAGE = 1
        const val APP_DRAWER_PAGE = 2
        const val FIRST_PANEL_PAGE = 3
    }
}
