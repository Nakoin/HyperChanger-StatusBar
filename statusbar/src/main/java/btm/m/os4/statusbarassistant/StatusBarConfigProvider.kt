// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 跨进程配置通道：SystemUI 侧的 hook 通过这个 provider 读取设置界面写入的偏好，
// 绕开 libxposed RemotePreferences 的进程缓存问题。
package btm.m.os4.statusbarassistant

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

class StatusBarConfigProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        val prefs = context!!.getSharedPreferences(REMOTE_PREFERENCE_GROUP, Context.MODE_PRIVATE)
        val cursor = MatrixCursor(arrayOf(COLUMN_KEY, COLUMN_TYPE, COLUMN_VALUE))
        prefs.all.forEach { (key, value) ->
            when (value) {
                null -> cursor.addRow(arrayOf<Any?>(key, TYPE_NULL, null))
                is Boolean -> cursor.addRow(arrayOf<Any?>(key, TYPE_BOOLEAN, if (value) 1 else 0))
                is Int -> cursor.addRow(arrayOf<Any?>(key, TYPE_INT, value))
                is Long -> cursor.addRow(arrayOf<Any?>(key, TYPE_LONG, value))
                is Float -> cursor.addRow(arrayOf<Any?>(key, TYPE_FLOAT, value))
                is String -> cursor.addRow(arrayOf<Any?>(key, TYPE_STRING, value))
                is Set<*> -> cursor.addRow(
                    arrayOf<Any?>(key, TYPE_STRING_SET, value.mapNotNull { it as? String }.joinToString("\u0001")),
                )
            }
        }
        return cursor
    }

    override fun getType(uri: Uri): String = CONTENT_TYPE

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val AUTHORITY = "btm.m.os4.statusbarassistant.config"
        const val CONTENT_TYPE = "vnd.android.cursor.dir/vnd.btm.m.os4.statusbarassistant.config"
        const val COLUMN_KEY = "config_key"
        const val COLUMN_TYPE = "config_type"
        const val COLUMN_VALUE = "config_value"
        const val TYPE_NULL = "null"
        const val TYPE_BOOLEAN = "boolean"
        const val TYPE_INT = "int"
        const val TYPE_LONG = "long"
        const val TYPE_FLOAT = "float"
        const val TYPE_STRING = "string"
        const val TYPE_STRING_SET = "string_set"
        val CONTENT_URI: Uri = Uri.parse("content://$AUTHORITY/config")
    }
}
