// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 精简版安全策略：只保留读取与运行时判定，去掉主模块的设置页存储与写回。
package btm.m.os4.statusbarassistant

import android.content.SharedPreferences

private const val SAFETY_PREFIX = "module_safety_v1_"
internal const val KEY_MODULE_ENABLED = SAFETY_PREFIX + "enabled"
internal const val KEY_SYSTEM_UI_SAFE = SAFETY_PREFIX + "system_ui"
internal const val KEY_PARTIAL_SAFE = SAFETY_PREFIX + "partial"
internal const val KEY_SAFE_SECTIONS = SAFETY_PREFIX + "sections"
internal const val KEY_LOG_ENABLED = SAFETY_PREFIX + "logging"
internal const val KEY_LOG_DETAIL = SAFETY_PREFIX + "detail"

enum class SafetySection(val title: String) {
    FRAMEWORK("系统框架"), GLASS("柔光玻璃参数调整"), DESKTOP("桌面"),
    STATUS_BAR("状态栏"), CONTROL_CENTER("控制中心"), LOCKSCREEN("锁屏"),
    NOTIFICATIONS("通知相关"), ISLAND("超级岛相关"), SETTINGS("设置"), NAVIGATION("底部导航栏"), GESTURE_HANDLE("全局手势提示线"),
}

internal data class ModuleSafetySettings(
    val enabled: Boolean = true,
    val systemUiSafe: Boolean = false,
    val partialSafe: Boolean = false,
    val sections: Set<SafetySection> = emptySet(),
    val logEnabled: Boolean = true,
    val detailedLogs: Boolean = false,
) {
    fun allows(section: SafetySection) = enabled && !(partialSafe && section in sections)
    fun allowsPackage(packageName: String): Boolean = enabled && when (packageName) {
        "system" -> allows(SafetySection.FRAMEWORK)
        "com.android.systemui", "miui.systemui.plugin" -> !systemUiSafe
        else -> true
    }
}

internal fun readModuleSafety(p: SharedPreferences) = ModuleSafetySettings(
    enabled = p.getBoolean(KEY_MODULE_ENABLED, true),
    systemUiSafe = p.getBoolean(KEY_SYSTEM_UI_SAFE, false),
    partialSafe = p.getBoolean(KEY_PARTIAL_SAFE, false),
    sections = p.getStringSet(KEY_SAFE_SECTIONS, emptySet()).orEmpty().mapNotNull { key ->
        SafetySection.entries.firstOrNull { it.name == key }
    }.toSet(),
    logEnabled = p.getBoolean(KEY_LOG_ENABLED, true),
    detailedLogs = p.getBoolean(KEY_LOG_DETAIL, false),
)

/** One immutable installation policy per process. Changes require process/device restart. */
object ModuleSafetyRuntime {
    @Volatile private var policy: ModuleSafetySettings? = null

    @JvmStatic
    fun initialize(prefs: SharedPreferences, packageName: String): Boolean {
        synchronized(this) { if (policy == null) policy = readModuleSafety(prefs) }
        return policy!!.allowsPackage(packageName)
    }

    @JvmStatic
    fun allows(section: SafetySection): Boolean = policy?.allows(section) ?: true
}
