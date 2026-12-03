// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// SharedPreferences 只读适配器：底层走 StatusBarConfigProvider，避开 libxposed RemotePreferences
// 的进程内缓存。所有初始化都延迟到首次读取，避开 onPackageLoaded 阶段 Application/Handler 尚未就绪。
package btm.m.os4.statusbarassistant

import android.content.Context
import android.content.SharedPreferences
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

class ProviderPreferences(context: Context? = null) : SharedPreferences {
    @Volatile
    private var appContext: Context? = context?.applicationContext ?: context
    private val cache = ConcurrentHashMap<String, Any>()
    private val listeners = CopyOnWriteArrayList<SharedPreferences.OnSharedPreferenceChangeListener>()
    private val initialized = AtomicBoolean(false)
    private val observerRegistered = AtomicBoolean(false)

    @Volatile
    private var observer: ContentObserver? = null

    private fun resolveContext(): Context? {
        appContext?.let { return it }
        // 必须用本进程自己的 Application Context：system context 的包名是 "android"，
        // 与 SystemUI 的 uid 不匹配，跨进程查询 provider 会抛 SecurityException。
        val resolved = runCatching {
            Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null) as? Context
        }.onFailure { Log.w(TAG, "resolveContext failed", it) }.getOrNull()
        if (resolved != null) appContext = resolved
        return resolved
    }

    private fun ensureLoaded() {
        if (initialized.get()) return
        synchronized(this) {
            if (initialized.get()) return
            if (resolveContext() == null) {
                Log.w(TAG, "ensureLoaded: context not ready, retry later")
                return
            }
            load()
            registerObserver()
            initialized.set(true)
        }
    }

    private fun load() {
        val ctx = resolveContext()
        if (ctx == null) {
            Log.w(TAG, "load: context is null, config unavailable")
            return
        }
        val next = HashMap<String, Any>()
        runCatching {
            ctx.contentResolver.query(StatusBarConfigProvider.CONTENT_URI, null, null, null, null)?.use { cursor ->
                val keyIndex = cursor.getColumnIndex(StatusBarConfigProvider.COLUMN_KEY)
                val typeIndex = cursor.getColumnIndex(StatusBarConfigProvider.COLUMN_TYPE)
                val valueIndex = cursor.getColumnIndex(StatusBarConfigProvider.COLUMN_VALUE)
                if (keyIndex < 0 || typeIndex < 0 || valueIndex < 0) {
                    Log.w(TAG, "load: provider columns missing")
                    return@use
                }
                while (cursor.moveToNext()) {
                    val key = cursor.getString(keyIndex) ?: continue
                    when (cursor.getString(typeIndex)) {
                        StatusBarConfigProvider.TYPE_BOOLEAN -> next[key] = cursor.getInt(valueIndex) != 0
                        StatusBarConfigProvider.TYPE_INT -> next[key] = cursor.getInt(valueIndex)
                        StatusBarConfigProvider.TYPE_LONG -> next[key] = cursor.getLong(valueIndex)
                        StatusBarConfigProvider.TYPE_FLOAT -> next[key] = cursor.getFloat(valueIndex)
                        StatusBarConfigProvider.TYPE_STRING -> cursor.getString(valueIndex)?.let { next[key] = it }
                        StatusBarConfigProvider.TYPE_STRING_SET -> {
                            val raw = cursor.getString(valueIndex).orEmpty()
                            next[key] = if (raw.isEmpty()) emptySet<String>() else raw.split("\u0001").toSet()
                        }
                    }
                }
            }
        }.onFailure { Log.w(TAG, "load: query failed", it) }
        cache.clear()
        cache.putAll(next)
        Log.i(TAG, "load: ${cache.size} keys = ${cache.keys}")
    }

    private fun registerObserver() {
        if (observerRegistered.getAndSet(true)) return
        runCatching {
            val looper = Looper.getMainLooper() ?: return
            val contentObserver = object : ContentObserver(Handler(looper)) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    val previous = HashMap(cache)
                    load()
                    val changed = (previous.keys + cache.keys).filter { previous[it] != cache[it] }
                    Log.i(TAG, "config changed keys=$changed")
                    changed.forEach { key ->
                        listeners.forEach { listener ->
                            runCatching { listener.onSharedPreferenceChanged(this@ProviderPreferences, key) }
                        }
                    }
                }
            }
            observer = contentObserver
            resolveContext()?.contentResolver?.registerContentObserver(
                StatusBarConfigProvider.CONTENT_URI, true, contentObserver,
            )
        }.onFailure { Log.w(TAG, "registerObserver failed", it) }
    }

    private fun <T> value(key: String, fallback: T): T {
        ensureLoaded()
        @Suppress("UNCHECKED_CAST")
        return (cache[key] as? T) ?: fallback
    }

    override fun getAll(): MutableMap<String, *> {
        ensureLoaded()
        return HashMap(cache)
    }

    override fun getString(key: String, defValue: String?): String? = value(key, defValue)
    override fun getStringSet(key: String, defValues: MutableSet<String>?): MutableSet<String>? {
        ensureLoaded()
        @Suppress("UNCHECKED_CAST")
        return (cache[key] as? Set<String>)?.toMutableSet() ?: defValues
    }

    override fun getInt(key: String, defValue: Int): Int = value(key, defValue)
    override fun getLong(key: String, defValue: Long): Long = value(key, defValue)
    override fun getFloat(key: String, defValue: Float): Float = value(key, defValue)
    override fun getBoolean(key: String, defValue: Boolean): Boolean = value(key, defValue)

    override fun contains(key: String): Boolean {
        ensureLoaded()
        return cache.containsKey(key)
    }

    override fun edit(): SharedPreferences.Editor = NoopEditor()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) {
        if (listener != null) listeners.add(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener?,
    ) {
        listeners.remove(listener)
    }

    /** hook 进程不负责写配置，编辑操作在设置界面完成。 */
    private class NoopEditor : SharedPreferences.Editor {
        override fun putString(key: String?, value: String?) = this
        override fun putStringSet(key: String?, values: MutableSet<String>?) = this
        override fun putInt(key: String?, value: Int) = this
        override fun putLong(key: String?, value: Long) = this
        override fun putFloat(key: String?, value: Float) = this
        override fun putBoolean(key: String?, value: Boolean) = this
        override fun remove(key: String?) = this
        override fun clear() = this
        override fun commit(): Boolean = true
        override fun apply() = Unit
    }

    companion object {
        private const val TAG = "HyperStatusBarConfig"
    }
}
