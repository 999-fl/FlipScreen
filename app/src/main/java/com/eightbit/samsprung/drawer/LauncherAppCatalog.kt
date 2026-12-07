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

import android.content.Context
import android.content.pm.ResolveInfo
import com.eightbit.pm.PackageRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object LauncherAppCatalog {
    private val refreshMutex = Mutex()
    private val mutablePackages = MutableStateFlow<List<ResolveInfo>?>(null)

    @Volatile
    private var packages: List<ResolveInfo>? = null

    val packagesFlow = mutablePackages.asStateFlow()

    fun cachedPackages(): List<ResolveInfo>? = packages

    suspend fun getPackages(context: Context, refresh: Boolean = false): List<ResolveInfo> {
        packages?.takeIf { !refresh }?.let { return it }
        return refreshMutex.withLock {
            packages?.takeIf { !refresh }?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                PackageRetriever(context.applicationContext)
                    .getFilteredPackageList()
                    .toList()
            }.also {
                packages = it
                mutablePackages.value = it
            }
        }
    }
}
