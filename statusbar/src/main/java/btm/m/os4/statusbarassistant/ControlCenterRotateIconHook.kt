// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// 控制中心状态栏方向锁定图标：按官方槽位注入（StatusBarIconController.setIcon("rotate", …)），
// 让图标和 WiFi/信号/电池一样由 SystemUI 排版，从而跟随布局与展开动画。
package btm.m.os4.statusbarassistant

import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedModule

internal class ControlCenterRotateIconHook(
    private val module: XposedModule,
    private val enabled: () -> Boolean,
) {
    private var observerRegistered = false
    private var lastInjected = false
    private var lastContext: Context? = null
    private var lastController: Any? = null

    fun install(classLoader: ClassLoader) {
        val clazz = runCatching { classLoader.loadClass(COMBINED_HEADER) }.getOrNull() ?: run {
            HookModuleLogger.log(module, ModuleLog.WARN, TAG, "CombinedHeaderController not found")
            return
        }
        listOf("start", "updateControlCenterHeaderLayout").forEach { name ->
            runCatching {
                module.hook(clazz.getDeclaredMethod(name))
                    .setExceptionMode(ExceptionMode.PROTECTIVE)
                    .setId("control-center:rotate-icon:$name")
                    .intercept { chain ->
                        val result = chain.proceed()
                        runCatching { sync(chain.thisObject) }
                        result
                    }
            }.onFailure {
                HookModuleLogger.log(module, ModuleLog.WARN, TAG, "Could not hook CombinedHeaderController.$name", it)
            }
        }
        HookModuleLogger.log(module, ModuleLog.INFO, TAG, "Installed control-center rotate-lock icon hook")
    }

    private fun sync(controller: Any) {
        val context = (field(controller, "headerView") as? android.view.View)?.context
            ?: (field(controller, "controlCenterStatusBar") as? android.view.View)?.context
            ?: return
        lastContext = context
        lastController = controller
        ensureObserver(context)
        apply(context, controller)
    }

    private fun ensureObserver(context: Context) {
        if (observerRegistered) return
        synchronized(this) {
            if (observerRegistered) return
            runCatching {
                context.contentResolver.registerContentObserver(
                    Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false,
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            val ctx = lastContext ?: return
                            val ctrl = lastController ?: return
                            runCatching { apply(ctx, ctrl) }
                        }
                    },
                )
                observerRegistered = true
            }
        }
    }

    private fun apply(context: Context, controller: Any) {
        val locked = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 0
        }.getOrDefault(false)
        val shouldShow = enabled() && locked
        if (shouldShow == lastInjected) return
        val iconController = findIconController(controller) ?: run {
            HookModuleLogger.log(module, ModuleLog.WARN, TAG, "StatusBarIconController not found on header controller")
            return
        }
        runCatching {
            val setIcon = iconController.javaClass.methods.firstOrNull {
                it.name == "setIcon" && it.parameterCount == 2 &&
                    it.parameterTypes[0] == String::class.java
            } ?: error("setIcon(String, StatusBarIcon) not found")
            val iconClass = setIcon.parameterTypes[1]
            val statusBarIcon = if (shouldShow) buildStatusBarIcon(context, iconClass) else null
            if (shouldShow && statusBarIcon == null) error("StatusBarIcon construction failed")
            if (statusBarIcon == null) {
                // 用空图标移除该槽位
                setIcon.invoke(iconController, ROTATE_SLOT, buildStatusBarIcon(context, iconClass))
            } else {
                setIcon.invoke(iconController, ROTATE_SLOT, statusBarIcon)
            }
            lastInjected = shouldShow
            HookModuleLogger.log(
                module, ModuleLog.INFO, TAG,
                "rotate slot ${if (shouldShow) "shown" else "hidden"} via ${iconController.javaClass.simpleName}",
            )
        }.onFailure {
            HookModuleLogger.log(module, ModuleLog.WARN, TAG, "Could not inject rotate slot", it)
        }
    }

    private fun buildStatusBarIcon(context: Context, iconClass: Class<*>): Any? = runCatching {
        val bitmap = renderBitmap(context)
        val icon = Icon.createWithBitmap(bitmap)
        val ctor = iconClass.constructors.firstOrNull { it.parameterCount == 5 } ?: return null
        ctor.newInstance("android", 0, "android", 0, icon)
    }.getOrNull()

    private fun findIconController(controller: Any): Any? {
        var type: Class<*>? = controller.javaClass
        while (type != null) {
            type.declaredFields.forEach { f ->
                if (f.type.name.contains("StatusBarIconController")) {
                    runCatching {
                        f.isAccessible = true
                        f.get(controller)
                    }.getOrNull()?.let { return it }
                }
            }
            type = type.superclass
        }
        return null
    }

    private fun renderBitmap(context: Context): Bitmap {
        val density = context.resources.displayMetrics.density
        val size = (16 * density).toInt().coerceAtLeast(12)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f * density
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        val cx = size / 2f
        val cy = size / 2f
        val radius = size * 0.42f
        val arc = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(arc, 140f, 250f, false, stroke)
        val bodyW = radius * 1.1f
        val bodyH = radius * 0.9f
        val bodyLeft = cx - bodyW / 2f
        val bodyTop = cy - bodyH * 0.1f
        val body = Path().apply {
            addRoundRect(bodyLeft, bodyTop, bodyLeft + bodyW, bodyTop + bodyH, radius * 0.18f, radius * 0.18f, Path.Direction.CW)
        }
        canvas.drawPath(body, fill)
        val shackle = RectF(
            cx - bodyW * 0.32f,
            bodyTop - bodyH * 0.62f,
            cx + bodyW * 0.32f,
            bodyTop + bodyH * 0.12f,
        )
        canvas.drawArc(shackle, 180f, 180f, false, stroke)
        return bitmap
    }

    private fun field(target: Any, name: String): Any? = runCatching {
        var type: Class<*>? = target.javaClass
        while (type != null) {
            val f = runCatching { type!!.getDeclaredField(name) }.getOrNull()
            if (f != null) {
                f.isAccessible = true
                return f.get(target)
            }
            type = type!!.superclass
        }
        null
    }.getOrNull()

    companion object {
        private const val TAG = "HyperStatusBarHook"
        private const val COMBINED_HEADER = "com.android.systemui.controlcenter.shade.CombinedHeaderController"
        private const val ROTATE_SLOT = "rotate"
    }
}
