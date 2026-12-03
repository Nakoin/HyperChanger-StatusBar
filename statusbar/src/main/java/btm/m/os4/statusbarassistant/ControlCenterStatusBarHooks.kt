// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 控制中心状态栏（头部）hook 编排：只装时钟/运营商/头部高度/连接组件这四块。
package btm.m.os4.statusbarassistant

import android.content.SharedPreferences
import io.github.libxposed.api.XposedModule

internal class ControlCenterStatusBarHooks(
    private val module: XposedModule,
) {
    private val headerHeightHook by lazy { ControlCenterHeaderHeightHook(module) }
    private val carrierHook by lazy { ControlCenterCarrierHook(module) }
    private val clockHook by lazy { ControlCenterClockHook(module) }

    private var installed = false

    companion object {
        @Volatile
        private var MODULE_PREFERENCES: android.content.SharedPreferences? = null
    }

    fun install(classLoader: ClassLoader, preferences: SharedPreferences) {
        if (!ModuleSafetyRuntime.allows(SafetySection.CONTROL_CENTER)) return
        if (installed) return
        installed = true
        MODULE_PREFERENCES = preferences
        headerHeightHook.install(classLoader, preferences)
        carrierHook.install(classLoader, preferences)
        clockHook.install(classLoader, preferences)
        HookModuleLogger.log(module, ModuleLog.INFO, "HyperStatusBarHook", "Installed control-center status-bar hooks")
    }

    fun onClassLoaded(clazz: Class<*>, preferences: SharedPreferences) {
        if (!ModuleSafetyRuntime.allows(SafetySection.CONTROL_CENTER)) return
        runCatching { headerHeightHook.onClassLoaded(clazz, preferences) }
        runCatching { carrierHook.onClassLoaded(clazz, preferences) }
        runCatching { clockHook.onClassLoaded(clazz, preferences) }
    }
}
