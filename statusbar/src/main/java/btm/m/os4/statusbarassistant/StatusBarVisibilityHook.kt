// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 状态栏专属可见性 hook：从 HyperChanger 的 installStatusBarVisibilityHook 中剥离出纯状态栏分支，
// 去掉了同一函数里属于控制中心/通知中心的编辑按钮与迷你窗逻辑。
package btm.m.os4.statusbarassistant

import android.content.SharedPreferences
import android.content.res.Resources
import android.view.View
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedInterface.HookBuilder
import io.github.libxposed.api.XposedModule
import btm.m.os4.statusbarassistant.ModuleLog as Log
import java.lang.ref.WeakReference
import java.lang.reflect.Executable
import java.util.WeakHashMap

internal class StatusBarVisibilityHook(
    private val module: XposedModule,
    private val hookDeoptimized: (Executable) -> HookBuilder,
    private val state: StatusBarHooks,
    private val logTag: String,
    private val appContext: () -> android.content.Context?,
) {
    private val resourceNames = WeakHashMap<Resources, HashMap<Int, String>>()
    private val loggedNames = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var wifiConnected = false
    @Volatile
    private var multiSim = false
    private var wifiRegistered = false

    private fun ensureWifiWatcher(context: android.content.Context?) {
        multiSim = runCatching {
            val manager = context?.getSystemService(android.content.Context.TELEPHONY_SUBSCRIPTION_SERVICE)
                as? android.telephony.SubscriptionManager ?: return@runCatching false
            manager.activeSubscriptionInfoCount >= 2
        }.getOrDefault(false)
        if (wifiRegistered || context == null) return
        synchronized(this) {
            if (wifiRegistered) return
            runCatching {
                val manager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                    as? android.net.ConnectivityManager ?: return
                wifiConnected = manager.isWifiTransportActive()
                manager.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: android.net.Network) {
                        wifiConnected = manager.isWifiTransportActive()
                    }
                    override fun onLost(network: android.net.Network) {
                        wifiConnected = manager.isWifiTransportActive()
                    }
                    override fun onCapabilitiesChanged(
                        network: android.net.Network,
                        capabilities: android.net.NetworkCapabilities,
                    ) {
                        wifiConnected = capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)
                    }
                })
                wifiRegistered = true
            }
        }
    }

    private fun android.net.ConnectivityManager.isWifiTransportActive(): Boolean = runCatching {
        val network = activeNetwork ?: return false
        getNetworkCapabilities(network)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)

    @Volatile
    private var installed = false

    fun install(classLoader: ClassLoader, preferences: SharedPreferences) {
        if (!ModuleSafetyRuntime.allows(SafetySection.STATUS_BAR)) return
        if (installed) return
        installed = true
        ensureWifiWatcher(appContext())
        runCatching {
            hookDeoptimized(View::class.java.getMethod("setVisibility", Int::class.javaPrimitiveType))
                .setExceptionMode(ExceptionMode.PROTECTIVE)
                .setId("status-bar:visibility")
                .intercept { chain ->
                    val view = chain.thisObject as? View
                    val requestedVisibility = chain.getArg(0) as? Int
                    val resourceName = cachedResourceEntryName(view)
                    // 0 keeps SystemUI's original presentation, 1 replaces it with the independent
                    // label, and 2 hides the network type completely.
                    val forcedHidden = state.isStackedSecondaryMobileRoot(view) || when (resourceName) {
                        null -> false
                        "mobile_signal", "mobile_signal_container" ->
                            state.shouldHideSystemMobileSignal(
                                view,
                                preferences.getInt(KEY_MOBILE_SIGNAL_HIDE_MODE, 0),
                            )
                        // 右上角原生的小 5G 标记：只要启用独立标签/隐藏就要收起。
                        "mobile_special_5G" -> {
                            val mode = preferences.getInt(KEY_MOBILE_NETWORK_TYPE_MODE, 0).coerceIn(0, 2)
                            val hideOnWifi = preferences.getBoolean(KEY_MOBILE_NETWORK_TYPE_HIDE_ON_WIFI, false)
                            mode != 0 || (hideOnWifi && wifiConnected)
                        }
                        "mobile_type" -> {
                            val mode = preferences.getInt(KEY_MOBILE_NETWORK_TYPE_MODE, 0).coerceIn(0, 2)
                            val hideOnWifi = preferences.getBoolean(KEY_MOBILE_NETWORK_TYPE_HIDE_ON_WIFI, false)
                            mode == 2 || (hideOnWifi && wifiConnected)
                        }
                        "mobile_type_single" -> {
                            val mode = preferences.getInt(KEY_MOBILE_NETWORK_TYPE_MODE, 0).coerceIn(0, 2)
                            mode != 0 && !(mode == 1 && state.isIndependentMobileTypeView(view))
                        }
                        "wifi_standard" -> preferences.getBoolean(KEY_HIDE_STATUS_BAR_WIFI_STANDARD, false)
                        "wifi_activity", "mobile_left_mobile_inout" ->
                            preferences.getBoolean(KEY_HIDE_STATUS_BAR_NETWORK_ACTIVITY, false)
                        "battery_text_digit_view" -> preferences.getBoolean(KEY_HIDE_STATUS_BAR_CLOCK_TEXT, false)
                        // 电池百分比：状态栏与控制中心分别取各自的配置，按视图所属容器区分。
                        "battery_percentage_container", "battery_text_view" ->
                            batteryPercentHidden(view, preferences)
                        else -> false
                    }
                    if (resourceName != null &&
                        (resourceName.contains("mobile") || resourceName.contains("5g", true) ||
                            resourceName.contains("battery") || resourceName.contains("wifi")) &&
                        loggedNames.add(resourceName)
                    ) {
                        HookModuleLogger.log(
                            module, Log.INFO, logTag,
                            "visibility name=$resourceName hidden=$forcedHidden requested=$requestedVisibility view=${view?.javaClass?.name}",
                        )
                    }
                    if (forcedHidden && requestedVisibility != View.GONE) {
                        chain.proceedWith(chain.thisObject, arrayOf(View.GONE))
                    } else {
                        chain.proceed()
                    }
                }

            state.installBatteryThemeAndTextHooks(classLoader, preferences)
            state.installBatteryInternalTextHooks(classLoader, preferences)
            state.installBatteryDrawableHistoryHook(preferences)

            HookModuleLogger.log(module, Log.INFO, logTag, "Installed standalone status-bar visibility hooks")
        }.onFailure { error ->
            installed = false
            HookModuleLogger.log(module, Log.WARN, logTag, "Could not install standalone status-bar visibility hooks", error)
        }
    }

    /** 视图是否位于控制中心头部内。 */
    private fun isInsideControlCenter(view: View?): Boolean {
        var current: View? = view
        var guard = 0
        while (current != null && guard++ < 40) {
            val name = current.javaClass.name
            if (name.contains("CombinedHeaderController") || name.contains("ControlCenterHeaderView")) return true
            current = current.parent as? View
        }
        return false
    }

    private fun batteryPercentHidden(view: View?, preferences: android.content.SharedPreferences): Boolean {
        val inControlCenter = isInsideControlCenter(view)
        val key = if (inControlCenter) KEY_CONTROL_CENTER_BATTERY_PERCENT_MODE else KEY_STATUS_BAR_BATTERY_PERCENT_MODE
        return preferences.getInt(key, 0).coerceIn(0, 2) == 2
    }

    private fun cachedResourceEntryName(view: View?): String? {
        if (view == null) return null
        val id = view.id
        if (id == View.NO_ID || id == 0) return null
        val resources = view.resources ?: return null
        synchronized(resourceNames) {
            val map = resourceNames[resources]
            if (map != null && map.containsKey(id)) {
                return map[id]?.takeIf { it.isNotEmpty() }
            }
        }
        val resolved = runCatching { resources.getResourceEntryName(id) }.getOrNull() ?: ""
        synchronized(resourceNames) {
            resourceNames.getOrPut(resources) { HashMap() }[id] = resolved
        }
        return resolved.takeIf { it.isNotEmpty() }
    }
}
