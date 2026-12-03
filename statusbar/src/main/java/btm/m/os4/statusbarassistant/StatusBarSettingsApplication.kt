// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 独立模块的 Application：绑定 libxposed 服务，把本地偏好推到 hook 进程读到的 RemotePreferences。
package btm.m.os4.statusbarassistant

import android.app.Application
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper

class StatusBarSettingsApplication : Application(), XposedServiceHelper.OnServiceListener {
    override fun onCreate() {
        super.onCreate()
        XposedServiceHelper.registerListener(this)
    }

    override fun onServiceBind(service: XposedService) {
        instance = service
        runCatching {
            val local = getSharedPreferences(REMOTE_PREFERENCE_GROUP, MODE_PRIVATE)
            publish(local, service.getRemotePreferences(REMOTE_PREFERENCE_GROUP))
        }
    }

    override fun onServiceDied(service: XposedService) {
        if (instance === service) instance = null
    }

    companion object {
        @Volatile
        var instance: XposedService? = null
            private set

        /** 把本地已写入的键整体推给 SystemUI 侧的 RemotePreferences。 */
        fun publish(local: android.content.SharedPreferences, remote: android.content.SharedPreferences) {
            val editor = remote.edit()
            local.all.forEach { (key, value) ->
                when (value) {
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is String -> editor.putString(key, value)
                    is Set<*> -> editor.putStringSet(key, value.mapNotNull { it as? String }.toSet())
                }
            }
            editor.apply()
        }
    }
}
