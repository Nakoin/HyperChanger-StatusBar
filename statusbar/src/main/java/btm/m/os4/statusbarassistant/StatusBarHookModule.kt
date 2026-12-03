// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 独立状态栏模块入口：只装载状态栏相关 hook，与 HyperChanger 主模块互不依赖。
package btm.m.os4.statusbarassistant

import android.content.Context
import android.content.SharedPreferences
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import btm.m.os4.statusbarassistant.ModuleLog as Log
import java.lang.reflect.Executable
import java.util.concurrent.atomic.AtomicBoolean

class StatusBarHookModule : XposedModule() {
    @Volatile
    private var systemUiApplicationContext: Context? = null

    private val installed = AtomicBoolean(false)

    private val statusBarHooks by lazy {
        StatusBarHooks(
            module = this,
            hookDeoptimized = ::hookDeoptimized,
            readInstanceField = ::readInstanceField,
            readInheritedField = ::readInheritedField,
            systemUiPackageName = SYSTEM_UI,
            keepThemeKey = KEY_KEEP_SOFT_GLASS_AFTER_GLOBAL_THEME,
            hideClockTextKey = KEY_HIDE_STATUS_BAR_CLOCK_TEXT,
            mobileNetworkTypeModeKey = KEY_MOBILE_NETWORK_TYPE_MODE,
            stackedMobileDualContainerId = stackedMobileDualContainerId,
            logTag = TAG,
            applicationContext = { systemUiApplicationContext },
        )
    }

    private val controlCenterStatusBarHooks by lazy {
        ControlCenterStatusBarHooks(this)
    }

    private val statusBarVisibilityHook by lazy {
        StatusBarVisibilityHook(this, ::hookDeoptimized, statusBarHooks, TAG) { systemUiApplicationContext }
    }

    /**
     * onPackageLoaded 早于 Application 创建，此时拿不到本进程 Context，
     * 跨进程读取配置会因 uid 不匹配被拒。这里先挂 Application.onCreate，
     * 等 Context 就绪后再安装真正的 hook。
     */
    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (param.packageName != SYSTEM_UI && param.packageName != SYSTEM_UI_PLUGIN) return
        runCatching {
            val applicationClass = param.defaultClassLoader.loadClass("android.app.Application")
            hookDeoptimized(applicationClass.getDeclaredMethod("onCreate"))
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .setId("status-bar:application-ready")
                .intercept { chain ->
                    val result = chain.proceed()
                    if (installed.compareAndSet(false, true)) {
                        val application = chain.thisObject as? Context
                        systemUiApplicationContext = application?.applicationContext
                        runCatching { install(param, application) }
                            .onFailure { HookModuleLogger.log(this, Log.ERROR, TAG, "Status-bar install failed", it) }
                    }
                    result
                }
        }.onFailure {
            HookModuleLogger.log(this, Log.ERROR, TAG, "Could not defer status-bar installation", it)
        }
    }

    private fun install(param: PackageLoadedParam, application: Context?) {
        val preferences: SharedPreferences = PreferencesFactory.create(this, application)
        runCatching {
            when (param.packageName) {
                SYSTEM_UI -> {
                    statusBarHooks.installImportedIconHooks(preferences)
                    statusBarHooks.installAdjustmentHooks(param.defaultClassLoader, preferences)
                    statusBarHooks.installStackedMobileSignalHooks(param.defaultClassLoader, preferences)
                    statusBarHooks.installIconsLeftHooks(param.defaultClassLoader, preferences)
                    statusBarVisibilityHook.install(param.defaultClassLoader, preferences)
                    controlCenterStatusBarHooks.install(param.defaultClassLoader, preferences)
                }
                SYSTEM_UI_PLUGIN -> statusBarHooks.installImportedIconHooks(preferences)
            }
        }.onFailure { error ->
            HookModuleLogger.log(this, Log.ERROR, TAG, "Status-bar hook installation failed in ${param.packageName}", error)
        }
    }

    internal fun hookDeoptimized(member: Executable) = runCatching {
        deoptimize(member)
    }.let { hook(member) }

    private fun readInstanceField(instance: Any, name: String): Any? {
        var type: Class<*>? = instance.javaClass
        while (type != null) {
            val field = runCatching { type.getDeclaredField(name) }.getOrNull()
            if (field != null) {
                return runCatching {
                    field.isAccessible = true
                    field.get(instance)
                }.getOrNull()
            }
            type = type.superclass
        }
        return null
    }

    private fun readInheritedField(target: Any?, name: String): Any? {
        var type = target?.javaClass
        while (type != null) {
            val value = runCatching {
                type.getDeclaredField(name).apply { isAccessible = true }.get(target)
            }.getOrNull()
            if (value != null) return value
            type = type.superclass
        }
        return null
    }

    companion object {
        private const val TAG = "HyperStatusBarHook"
        private const val SYSTEM_UI = "com.android.systemui"
        private const val SYSTEM_UI_PLUGIN = "miui.systemui.plugin"
        private const val KEY_KEEP_SOFT_GLASS_AFTER_GLOBAL_THEME = "keep_soft_glass_after_global_theme"
        private val stackedMobileDualContainerId = android.view.View.generateViewId()
    }
}
