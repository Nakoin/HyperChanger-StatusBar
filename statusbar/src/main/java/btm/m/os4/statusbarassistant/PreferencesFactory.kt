// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 配置通道选择：优先 ContentProvider（实时），拿不到数据时回退 libxposed RemotePreferences，
// 保证任何环境下都不会退化成「全部默认值」。
package btm.m.os4.statusbarassistant

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.github.libxposed.api.XposedModule

object PreferencesFactory {
    private const val TAG = "HyperStatusBarConfig"

    @Volatile
    private var cached: SharedPreferences? = null

    fun create(module: XposedModule, context: Context?): SharedPreferences {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val provider = runCatching { ProviderPreferences(context) }
                .onFailure { Log.w(TAG, "provider prefs construction failed", it) }
                .getOrNull()
            val providerKeys = provider?.let {
                runCatching { it.getAll().keys }.getOrNull()
            }
            val resolved = if (!providerKeys.isNullOrEmpty()) {
                Log.i(TAG, "using provider prefs keys=$providerKeys")
                provider!!
            } else {
                Log.w(TAG, "provider prefs empty, falling back to RemotePreferences")
                module.getRemotePreferences(REMOTE_PREFERENCE_GROUP)
            }
            cached = resolved
            return resolved
        }
    }
}
