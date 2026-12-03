// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 控制中心磁贴标题的多语言兜底：hook 进程没有语言表，直接返回内置中文。
package btm.m.os4.statusbarassistant

import android.content.Context

object UnlockIslandRuntime {
    @JvmStatic
    fun tr(context: Context?, key: String, fallback: String): String = fallback
}
