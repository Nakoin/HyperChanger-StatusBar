// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.statusbarassistant

import android.content.SharedPreferences
import io.github.libxposed.api.XposedInterface

/** Hook-only adapter for the standalone status-bar module. */
object HookModuleLogger {
    @JvmStatic
    fun attach(api: XposedInterface, prefs: SharedPreferences) {
        ModuleLogger.attach(prefs) { priority, tag, message, error -> api.log(priority, tag, message, error) }
    }

    @JvmStatic @JvmOverloads
    fun log(api: XposedInterface, priority: Int, tag: String, message: String, error: Throwable? = null) {
        ModuleLogger.emit(priority, tag, message, error)
    }
}
