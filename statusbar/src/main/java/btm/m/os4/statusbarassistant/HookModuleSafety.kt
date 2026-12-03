// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
package btm.m.os4.statusbarassistant

import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

/** Attaches the log sink and initializes the per-process installation policy. */
object HookModuleSafety {
    @JvmStatic
    fun enter(module: XposedModule, packageName: String, context: android.content.Context?): Boolean {
        val prefs: android.content.SharedPreferences = PreferencesFactory.create(module, context)
        HookModuleLogger.attach(module as XposedInterface, prefs)
        return ModuleSafetyRuntime.initialize(prefs, packageName)
    }
}
