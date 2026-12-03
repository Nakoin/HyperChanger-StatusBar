// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// hook 进程没有主模块的语言表，这里直接返回内置中文兜底串。
package btm.m.os4.statusbarassistant

internal fun tr(key: String, fallback: String): String = fallback
