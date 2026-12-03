// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 独立状态栏模块的精简日志设施：只保留框架日志通道，去掉主模块的日志落盘仓库。
package btm.m.os4.statusbarassistant

import android.content.SharedPreferences
import android.util.Log

/** One output policy for Kotlin/Java hooks. Never throws into a hook. */
object ModuleLogger {
    @Volatile private var preferences: SharedPreferences? = null
    @Volatile private var framework: ((Int, String, String, Throwable?) -> Unit)? = null

    internal fun attach(prefs: SharedPreferences, sink: (Int, String, String, Throwable?) -> Unit) {
        framework = sink
        preferences = prefs
    }

    @JvmStatic @JvmOverloads
    fun emit(priority: Int, tag: String, message: String, error: Throwable? = null): Int {
        return runCatching {
            val p = preferences
            if (p?.getBoolean(KEY_LOG_ENABLED, true) == false) return 0
            if (priority < Log.INFO && p?.getBoolean(KEY_LOG_DETAIL, false) != true) return 0
            val label = if (tag == "CRASH" || priority == Log.ASSERT) "CRASH" else tag
            val text = "[HyperStatusBar][$label] $message"
            val sink = framework
            if (sink != null) sink(priority, "HyperStatusBar", text, error)
            else Log.println(priority, "HyperStatusBar", text + (error?.let { "\n" + Log.getStackTraceString(it) } ?: ""))
            0
        }.getOrDefault(0)
    }
}

/** Android Log compatible facade, retaining call-site priority and throwable information. */
object ModuleLog {
    const val VERBOSE = Log.VERBOSE
    const val DEBUG = Log.DEBUG
    const val INFO = Log.INFO
    const val WARN = Log.WARN
    const val ERROR = Log.ERROR
    const val ASSERT = Log.ASSERT
    @JvmStatic @JvmOverloads fun v(tag: String, msg: String, error: Throwable? = null) = ModuleLogger.emit(VERBOSE, tag, msg, error)
    @JvmStatic @JvmOverloads fun d(tag: String, msg: String, error: Throwable? = null) = ModuleLogger.emit(DEBUG, tag, msg, error)
    @JvmStatic @JvmOverloads fun i(tag: String, msg: String, error: Throwable? = null) = ModuleLogger.emit(INFO, tag, msg, error)
    @JvmStatic @JvmOverloads fun w(tag: String, msg: String, error: Throwable? = null) = ModuleLogger.emit(WARN, tag, msg, error)
    @JvmStatic fun w(tag: String, error: Throwable) = ModuleLogger.emit(WARN, tag, error.toString(), error)
    @JvmStatic @JvmOverloads fun e(tag: String, msg: String, error: Throwable? = null) = ModuleLogger.emit(ERROR, tag, msg, error)
    @JvmStatic fun getStackTraceString(error: Throwable?) = Log.getStackTraceString(error)
}
