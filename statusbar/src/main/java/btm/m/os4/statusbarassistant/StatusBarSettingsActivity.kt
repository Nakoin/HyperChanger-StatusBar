package btm.m.os4.statusbarassistant

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class StatusBarSettingsActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var root: FrameLayout
    private var page: Page = Page.STATUS_BAR

    private enum class Page { STATUS_BAR, CONTROL_CENTER, ICON_LAYOUT, SIGNAL, CLOCK, DUAL_SIM }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences(REMOTE_PREFERENCE_GROUP, MODE_PRIVATE)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(BG))
        // 不改变窗口像素格式：强制 OPAQUE 会让 SystemUI 跳过控制中心的模糊合成。
        root = FrameLayout(this).apply { setBackgroundColor(BG) }
        setContentView(root)
        render()
    }

    override fun onResume() {
        super.onResume()
        val service = StatusBarSettingsApplication.instance ?: return
        runCatching {
            StatusBarSettingsApplication.publish(prefs, service.getRemotePreferences(REMOTE_PREFERENCE_GROUP))
            contentResolver.notifyChange(StatusBarConfigProvider.CONTENT_URI, null)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (isSubPage()) {
            page = when (page) {
                Page.ICON_LAYOUT, Page.SIGNAL -> Page.STATUS_BAR
                else -> Page.CONTROL_CENTER
            }
            render()
            return
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    private fun isSubPage(): Boolean =
        page == Page.ICON_LAYOUT || page == Page.SIGNAL || page == Page.CLOCK || page == Page.DUAL_SIM

    // ---------- 页面 ----------

    private fun render() {
        // 重建页面时保留滚动位置，避免点下方设置后跳回顶部。
        val previousScroll = (root.getChildAt(0) as? ScrollView)?.scrollY ?: 0
        val scroll = ScrollView(this).apply { isFillViewport = true }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(28) + statusBarHeightPx(), dp(18), dp(40))
        }
        column.addView(headerBar())
        column.addView(heroTitle())

        when (page) {
            Page.STATUS_BAR -> renderStatusBar(column)
            Page.CONTROL_CENTER -> renderControlCenter(column)
            Page.ICON_LAYOUT -> renderIconLayout(column)
            Page.SIGNAL -> renderSignal(column)
            Page.CLOCK -> renderClock(column)
            Page.DUAL_SIM -> renderDualSim(column)
        }

        scroll.addView(column)
        root.removeAllViews()
        root.addView(scroll)
        if (previousScroll > 0) {
            scroll.post { scroll.scrollTo(0, previousScroll) }
        }
    }

    private fun renderStatusBar(parent: LinearLayout) {
        parent.addView(sectionLabel("状态栏显示"))
        parent.addView(card(
            selectRow("状态栏显秒", secondsModeLabel(prefs.getInt(KEY_STATUS_BAR_SECONDS_MODE, 0))) {
                choose("状态栏显秒", arrayOf("不显示", "长按显示", "始终显示"), prefs.getInt(KEY_STATUS_BAR_SECONDS_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_STATUS_BAR_SECONDS_MODE, i) }
                }
            },
            selectRow("长按后的显示时间", durationLabel(prefs.getInt(KEY_STATUS_BAR_SECONDS_DURATION, 30))) {
                choose("长按后的显示时间", DURATION_LABELS, durationIndex(prefs.getInt(KEY_STATUS_BAR_SECONDS_DURATION, 30))) { i ->
                    write { it.putInt(KEY_STATUS_BAR_SECONDS_DURATION, DURATION_SECONDS[i]) }
                }
            },
            navRow("状态栏调整", "图标尺寸、间距与左移") { page = Page.ICON_LAYOUT; render() },
            switchRow("隐藏网络上传下载标志", prefs.getBoolean(KEY_HIDE_STATUS_BAR_NETWORK_ACTIVITY, false)) { on ->
                write { it.putBoolean(KEY_HIDE_STATUS_BAR_NETWORK_ACTIVITY, on) }
            },
            switchRow("隐藏状态栏电池内文本", prefs.getBoolean(KEY_HIDE_STATUS_BAR_CLOCK_TEXT, false)) { on ->
                write { it.putBoolean(KEY_HIDE_STATUS_BAR_CLOCK_TEXT, on) }
            },
            selectRow("状态栏电池百分比显示", batteryPercentLabel(prefs.getInt(KEY_STATUS_BAR_BATTERY_PERCENT_MODE, 0))) {
                choose("状态栏电池百分比显示", BATTERY_PERCENT_LABELS, prefs.getInt(KEY_STATUS_BAR_BATTERY_PERCENT_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_STATUS_BAR_BATTERY_PERCENT_MODE, i) }
                }
            },
            navRow("状态栏信号自定义", "双排信号、网络制式、隐藏模式") { page = Page.SIGNAL; render() },
        ))
    }

    private fun renderControlCenter(parent: LinearLayout) {
        parent.addView(sectionLabel("控制中心"))
        parent.addView(card(
            sliderRow("自定义控制中心顶栏高度", " dp",
                -30, 30, prefs.getInt(KEY_CONTROL_CENTER_HEADER_HEIGHT_OFFSET, 0)) { v ->
                write { it.putInt(KEY_CONTROL_CENTER_HEADER_HEIGHT_OFFSET, v) }
            },
            selectRow("控制中心顶部显示内容", topContentLabel(prefs.getInt(KEY_CONTROL_CENTER_TOP_CONTENT_MODE, 0))) {
                choose("控制中心顶部显示内容", arrayOf("系统默认", "时钟", "信号"), prefs.getInt(KEY_CONTROL_CENTER_TOP_CONTENT_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_TOP_CONTENT_MODE, i) }
                }
            },
            navRow("大时钟设置", clockSubtitle()) { page = Page.CLOCK; render() },
            selectRow("信号图标样式", signalStyleLabel(prefs.getInt(KEY_CONTROL_CENTER_SIGNAL_ICON_STYLE, 0))) {
                choose("信号图标样式", arrayOf("跟随状态栏", "iOS", "圆点信号"), prefs.getInt(KEY_CONTROL_CENTER_SIGNAL_ICON_STYLE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_SIGNAL_ICON_STYLE, i) }
                }
            },
            selectRow("双卡文本显示样式", if (prefs.getInt(KEY_CONTROL_CENTER_SIM_BADGE_STYLE, 0) == 0) "镂空" else "描边") {
                choose("双卡文本显示样式", arrayOf("镂空", "描边"), prefs.getInt(KEY_CONTROL_CENTER_SIM_BADGE_STYLE, 0).coerceIn(0, 1)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_SIM_BADGE_STYLE, i) }
                }
            },
            switchRow("镂空显示 Emoji", prefs.getBoolean(KEY_CONTROL_CENTER_SIM_BADGE_KNOCKOUT_EMOJI, false)) { on ->
                write { it.putBoolean(KEY_CONTROL_CENTER_SIM_BADGE_KNOCKOUT_EMOJI, on) }
            },
            navRow("双卡文本自定义", dualSimSubtitle()) { page = Page.DUAL_SIM; render() },
            switchRow("独立电池百分比显示在电池左侧", prefs.getBoolean(KEY_CONTROL_CENTER_SIGNAL_BATTERY_PERCENT_LEFT, false)) { on ->
                write { it.putBoolean(KEY_CONTROL_CENTER_SIGNAL_BATTERY_PERCENT_LEFT, on) }
            },
            selectRow("控制中心中电池百分比显示", batteryPercentLabel(prefs.getInt(KEY_CONTROL_CENTER_BATTERY_PERCENT_MODE, 0))) {
                choose("控制中心中电池百分比显示", BATTERY_PERCENT_LABELS, prefs.getInt(KEY_CONTROL_CENTER_BATTERY_PERCENT_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_BATTERY_PERCENT_MODE, i) }
                }
            },
        ))

        parent.addView(sectionLabel("运营商"))
        parent.addView(card(
            selectRow("运营商网络标识", hdModeLabel(prefs.getInt(KEY_CONTROL_CENTER_CARRIER_HD_MODE, 0))) {
                choose("运营商网络标识", arrayOf("不隐藏", "隐藏 HD", "替换为真实数据网络类型"), prefs.getInt(KEY_CONTROL_CENTER_CARRIER_HD_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_CARRIER_HD_MODE, i) }
                }
            },
            switchRow("自定义运营商文本", prefs.getBoolean(KEY_CONTROL_CENTER_CARRIER_CUSTOM_ENABLED, false)) { on ->
                write { it.putBoolean(KEY_CONTROL_CENTER_CARRIER_CUSTOM_ENABLED, on) }
            },
            textRow("运营商文本", prefs.getString(KEY_CONTROL_CENTER_CARRIER_CUSTOM_TEXT, "").orEmpty().ifBlank { "未设置" }) {
                input("运营商文本", prefs.getString(KEY_CONTROL_CENTER_CARRIER_CUSTOM_TEXT, "").orEmpty()) { v ->
                    write { it.putString(KEY_CONTROL_CENTER_CARRIER_CUSTOM_TEXT, v) }
                }
            },
            selectRow("隐藏运营商", carrierHideLabel(prefs.getInt(KEY_CONTROL_CENTER_CARRIER_HIDE_MODE, 0))) {
                choose("隐藏运营商", arrayOf("不隐藏", "隐藏卡1", "隐藏卡2", "隐藏非上网卡", "隐藏上网卡", "全部隐藏"), prefs.getInt(KEY_CONTROL_CENTER_CARRIER_HIDE_MODE, 0).coerceIn(0, 5)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_CARRIER_HIDE_MODE, i) }
                }
            },
        ))

        parent.addView(sectionLabel("磁贴"))
        parent.addView(card(
            selectRow("控制中心 5G 开关磁贴", tile5gLabel(prefs.getInt(KEY_CONTROL_CENTER_5G_TILE_MODE, 0))) {
                choose("控制中心 5G 开关磁贴", arrayOf("隐藏", "字重 Regular", "字重 Semi Bold", "字重 Black", "图形"), prefs.getInt(KEY_CONTROL_CENTER_5G_TILE_MODE, 0).coerceIn(0, 4)) { i ->
                    write { it.putInt(KEY_CONTROL_CENTER_5G_TILE_MODE, i) }
                }
            },
            switchRow("控制中心添加 Google 服务磁贴", prefs.getBoolean(KEY_CONTROL_CENTER_GMS_TILE_ENABLED, false)) { on ->
                write { it.putBoolean(KEY_CONTROL_CENTER_GMS_TILE_ENABLED, on) }
            },
            switchRow("控制中心隐藏底部编辑按钮", prefs.getBoolean(KEY_HIDE_CONTROL_CENTER_EDIT_BUTTON, false)) { on ->
                write { it.putBoolean(KEY_HIDE_CONTROL_CENTER_EDIT_BUTTON, on) }
            },
        ))
    }

    private fun renderIconLayout(parent: LinearLayout) {
        parent.addView(sectionLabel("状态栏图标"))
        parent.addView(card(
            sliderRow("图标尺寸", "%",
                -50, 50, prefs.getFloat(KEY_STATUS_BAR_ICON_SIZE_PERCENT, 0f).toInt()) { v ->
                write { it.putFloat(KEY_STATUS_BAR_ICON_SIZE_PERCENT, v.toFloat()) }
            },
            sliderRow("图标间距", "%",
                -50, 50, prefs.getInt(KEY_STATUS_BAR_ICON_SPACING_PERCENT, 0)) { v ->
                write { it.putInt(KEY_STATUS_BAR_ICON_SPACING_PERCENT, v) }
            },
            switchRow("图标左移到时钟右侧", prefs.getBoolean(KEY_STATUS_BAR_LEFT_ICONS_ENABLED, false)) { on ->
                write { it.putBoolean(KEY_STATUS_BAR_LEFT_ICONS_ENABLED, on) }
            },
        ))
        parent.addView(sectionLabel("左移的图标"))
        parent.addView(card(
            *StatusBarLeftIconCatalog.options.map { option ->
                switchRow(option.titleFallback, leftSlotEnabled(option.slot)) { on ->
                    val slots = prefs.getString(KEY_STATUS_BAR_LEFT_ICONS_SLOTS, "zen").orEmpty()
                        .split(",").filter { it.isNotBlank() }.toMutableSet()
                    if (on) slots.add(option.slot) else slots.remove(option.slot)
                    write { it.putString(KEY_STATUS_BAR_LEFT_ICONS_SLOTS, slots.joinToString(",")) }
                    render()
                }
            }.toTypedArray(),
        ))
    }

    private fun renderSignal(parent: LinearLayout) {
        parent.addView(sectionLabel("双排信号"))
        parent.addView(card(
            switchRow("双排信号", prefs.getBoolean(KEY_STACKED_MOBILE_SIGNAL_ENABLED, false)) { on ->
                write { it.putBoolean(KEY_STACKED_MOBILE_SIGNAL_ENABLED, on) }
            },
            sliderRow("缩放", "%",
                -50, 50, scalePercent(KEY_STACKED_MOBILE_SIGNAL_SCALE)) { v ->
                write { it.putFloat(KEY_STACKED_MOBILE_SIGNAL_SCALE, 1f + v / 100f) }
            },
            sliderRow("垂直偏移", " dp",
                -20, 20, prefs.getFloat(KEY_STACKED_MOBILE_SIGNAL_VERTICAL_OFFSET, 0f).toInt()) { v ->
                write { it.putFloat(KEY_STACKED_MOBILE_SIGNAL_VERTICAL_OFFSET, v.toFloat()) }
            },
            sliderRow("左边距", " dp",
                -20, 20, prefs.getFloat(KEY_STACKED_MOBILE_SIGNAL_LEFT_MARGIN, 0f).toInt()) { v ->
                write { it.putFloat(KEY_STACKED_MOBILE_SIGNAL_LEFT_MARGIN, v.toFloat()) }
            },
            sliderRow("右边距", " dp",
                -20, 20, prefs.getFloat(KEY_STACKED_MOBILE_SIGNAL_RIGHT_MARGIN, 0f).toInt()) { v ->
                write { it.putFloat(KEY_STACKED_MOBILE_SIGNAL_RIGHT_MARGIN, v.toFloat()) }
            },
        ))

        parent.addView(sectionLabel("网络制式"))
        parent.addView(card(
            selectRow("网络制式", networkTypeLabel(prefs.getInt(KEY_MOBILE_NETWORK_TYPE_MODE, 0))) {
                choose("网络制式", arrayOf("原始", "独立标签", "隐藏"), prefs.getInt(KEY_MOBILE_NETWORK_TYPE_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_MOBILE_NETWORK_TYPE_MODE, i) }
                }
            },
            switchRow("连 WiFi 时隐藏移动网络标签", prefs.getBoolean(KEY_MOBILE_NETWORK_TYPE_HIDE_ON_WIFI, false)) { on ->
                write { it.putBoolean(KEY_MOBILE_NETWORK_TYPE_HIDE_ON_WIFI, on) }
            },
            selectRow("位置", if (prefs.getInt(KEY_MOBILE_NETWORK_TYPE_POSITION, 0) == 0) "信号塔左侧" else "信号塔右侧") {
                choose("位置", arrayOf("信号塔左侧", "信号塔右侧"), prefs.getInt(KEY_MOBILE_NETWORK_TYPE_POSITION, 0).coerceIn(0, 1)) { i ->
                    write { it.putInt(KEY_MOBILE_NETWORK_TYPE_POSITION, i) }
                }
            },
            sliderRow("缩放", "%",
                -50, 50, scalePercent(KEY_MOBILE_NETWORK_TYPE_SCALE)) { v ->
                write { it.putFloat(KEY_MOBILE_NETWORK_TYPE_SCALE, 1f + v / 100f) }
            },
            sliderRow("垂直偏移", " dp",
                -20, 20, prefs.getFloat(KEY_MOBILE_NETWORK_TYPE_VERTICAL_OFFSET, 0f).toInt()) { v ->
                write { it.putFloat(KEY_MOBILE_NETWORK_TYPE_VERTICAL_OFFSET, v.toFloat()) }
            },
            sliderRow("左边距", " dp",
                -20, 20, prefs.getFloat(KEY_MOBILE_NETWORK_TYPE_LEFT_MARGIN, 0f).toInt()) { v ->
                write { it.putFloat(KEY_MOBILE_NETWORK_TYPE_LEFT_MARGIN, v.toFloat()) }
            },
            sliderRow("右边距", " dp",
                -20, 20, prefs.getFloat(KEY_MOBILE_NETWORK_TYPE_RIGHT_MARGIN, 0f).toInt()) { v ->
                write { it.putFloat(KEY_MOBILE_NETWORK_TYPE_RIGHT_MARGIN, v.toFloat()) }
            },
            switchRow("加粗", prefs.getBoolean(KEY_MOBILE_NETWORK_TYPE_BOLD, false)) { on ->
                write { it.putBoolean(KEY_MOBILE_NETWORK_TYPE_BOLD, on) }
            },
            switchRow("收缩 5G-A", prefs.getBoolean(KEY_MOBILE_NETWORK_TYPE_SHRINK_5GA_A, false)) { on ->
                write { it.putBoolean(KEY_MOBILE_NETWORK_TYPE_SHRINK_5GA_A, on) }
            },
            textRow("自定义文本", prefs.getString(KEY_MOBILE_NETWORK_TYPE_CUSTOM_TEXT, "").orEmpty().ifBlank { "未设置" }) {
                input("自定义文本", prefs.getString(KEY_MOBILE_NETWORK_TYPE_CUSTOM_TEXT, "").orEmpty()) { v ->
                    write { it.putString(KEY_MOBILE_NETWORK_TYPE_CUSTOM_TEXT, v) }
                }
            },
        ))

        parent.addView(sectionLabel("运营商信号"))
        parent.addView(card(
            selectRow("运营商信号", signalHideLabel(prefs.getInt(KEY_MOBILE_SIGNAL_HIDE_MODE, 0))) {
                choose("运营商信号", arrayOf("显示", "仅独立标签", "隐藏"), prefs.getInt(KEY_MOBILE_SIGNAL_HIDE_MODE, 0).coerceIn(0, 2)) { i ->
                    write { it.putInt(KEY_MOBILE_SIGNAL_HIDE_MODE, i) }
                }
            },
        ))
    }

    private fun renderClock(parent: LinearLayout) {
        parent.addView(sectionLabel("控制中心大时钟"))
        parent.addView(card(
            textRow("大时钟格式", prefs.getString(KEY_CONTROL_CENTER_CLOCK_FORMAT, "HH:mm").orEmpty().ifBlank { "HH:mm" }) {
                input("大时钟格式", prefs.getString(KEY_CONTROL_CENTER_CLOCK_FORMAT, "HH:mm").orEmpty()) { v ->
                    write { it.putString(KEY_CONTROL_CENTER_CLOCK_FORMAT, v) }
                }
            },
            sliderRow("大时钟大小", " sp",
                20, 90, prefs.getFloat(KEY_CONTROL_CENTER_CLOCK_SIZE, 48f).toInt()) { v ->
                write { it.putFloat(KEY_CONTROL_CENTER_CLOCK_SIZE, v.toFloat()) }
            },
            sliderRow("与日期行间距", " dp",
                0, 40, prefs.getFloat(KEY_CONTROL_CENTER_CLOCK_GAP, 8f).toInt()) { v ->
                write { it.putFloat(KEY_CONTROL_CENTER_CLOCK_GAP, v.toFloat()) }
            },
        ))
    }

    private fun renderDualSim(parent: LinearLayout) {
        parent.addView(sectionLabel("双卡文本"))
        parent.addView(card(
            textRow("卡 1 文本", prefs.getString(KEY_CONTROL_CENTER_SIGNAL_SIM1_LABEL, "").orEmpty().ifBlank { "留空显示 1" }) {
                input("卡 1 文本", prefs.getString(KEY_CONTROL_CENTER_SIGNAL_SIM1_LABEL, "").orEmpty()) { v ->
                    write { it.putString(KEY_CONTROL_CENTER_SIGNAL_SIM1_LABEL, v) }
                }
            },
            textRow("卡 2 文本", prefs.getString(KEY_CONTROL_CENTER_SIGNAL_SIM2_LABEL, "").orEmpty().ifBlank { "留空显示 2" }) {
                input("卡 2 文本", prefs.getString(KEY_CONTROL_CENTER_SIGNAL_SIM2_LABEL, "").orEmpty()) { v ->
                    write { it.putString(KEY_CONTROL_CENTER_SIGNAL_SIM2_LABEL, v) }
                }
            },
        ))
    }

    // ---------- 基础控件 ----------

    private fun headerBar(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val isSub = isSubPage()
        addView(textView(if (isSub) "←" else "", 26f, Color.WHITE).apply {
            setPadding(dp(2), 0, dp(10), 0)
            if (isSub) {
                setOnClickListener {
                    page = when (page) {
                        Page.ICON_LAYOUT, Page.SIGNAL -> Page.STATUS_BAR
                        else -> Page.CONTROL_CENTER
                    }
                    render()
                }
            }
        })
        addView(textView(pageTitle(), 26f, Color.WHITE).apply {
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        addView(View(this@StatusBarSettingsActivity), LinearLayout.LayoutParams(0, 1, 1f))
        addView(textView("重启", 14f, Color.parseColor("#0A84FF")).apply {
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = rounded(0xFF2C2C2E.toInt(), 18f)
            setOnClickListener { restartSystemUi() }
        })
    }

    private fun heroTitle(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(6), 0, dp(4))
        if (page == Page.STATUS_BAR || page == Page.CONTROL_CENTER) {
            addView(LinearLayout(this@StatusBarSettingsActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(14), 0, 0)
                addView(tab("状态栏", page == Page.STATUS_BAR) { page = Page.STATUS_BAR; render() })
                addView(tab("控制中心", page == Page.CONTROL_CENTER) { page = Page.CONTROL_CENTER; render() })
            })
        }
    }

    private fun tab(label: String, active: Boolean, onClick: () -> Unit): View = textView(label, 14f, if (active) Color.WHITE else Color.parseColor("#8E8E93")).apply {
        setPadding(dp(16), dp(8), dp(16), dp(8))
        background = rounded(if (active) Color.parseColor("#2C2C2E") else Color.TRANSPARENT, 16f)
        setOnClickListener { onClick() }
    }

    private fun restartButton(): View = textView("重启系统界面", 14f, Color.parseColor("#0A84FF")).apply {
        gravity = Gravity.CENTER
        setPadding(0, dp(16), 0, dp(16))
        background = rounded(0xFF1C1C1E.toInt(), 20f)
        setOnClickListener { restartSystemUi() }
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(22) }
    }

    private fun sectionLabel(text: String): View = textView(text, 13f, Color.parseColor("#8E8E93")).apply {
        setPadding(dp(6), dp(18), 0, dp(8))
    }

    private fun card(vararg rows: View): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(CARD, 24f)
            setPadding(dp(18), dp(4), dp(18), dp(4))
        }
        rows.forEachIndexed { index, row ->
            if (index > 0) container.addView(divider())
            container.addView(row)
        }
        return container
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(Color.parseColor("#2A2A2C"))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
    }

    private fun rowShell(title: String, subtitle: String?, trailing: View, onClick: (() -> Unit)?): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(14))
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(textView(title, 15f, Color.WHITE))
        if (!subtitle.isNullOrBlank()) {
            texts.addView(textView(subtitle, 12f, Color.parseColor("#8E8E93")).apply { setPadding(0, dp(3), 0, 0) })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(trailing)
        if (onClick != null) row.setOnClickListener { onClick() }
        return row
    }

    private fun switchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val toggle = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        return rowShell(title, null, toggle, null)
    }

    private fun selectRow(title: String, subtitle: String, onClick: () -> Unit): View =
        rowShell(title, subtitle, textView("▾", 16f, Color.parseColor("#8E8E93")).apply {
            setPadding(dp(6), 0, dp(2), 0)
        }, onClick)

    private fun navRow(title: String, subtitle: String, onClick: () -> Unit): View =
        rowShell(title, subtitle, textView("›", 22f, Color.parseColor("#8E8E93")).apply {
            setPadding(dp(6), 0, dp(2), 0)
        }, onClick)

    private fun textRow(title: String, subtitle: String, onClick: () -> Unit): View =
        rowShell(title, subtitle, textView("›", 22f, Color.parseColor("#8E8E93")).apply {
            setPadding(dp(6), 0, dp(2), 0)
        }, onClick)

    private fun sliderRow(
        title: String,
        unit: String,
        min: Int,
        max: Int,
        value: Int,
        onChange: (Int) -> Unit,
    ): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(10))
        }
        val valueView = textView("$value$unit", 12f, Color.parseColor("#8E8E93"))
        valueView.setPadding(0, dp(3), 0, dp(4))
        valueView.setOnClickListener {
            input("$title（$min ~ $max）", valueView.text.toString().removeSuffix(unit).trim()) { raw ->
                raw.toIntOrNull()?.let { typed ->
                    val clamped = typed.coerceIn(min, max)
                    onChange(clamped)
                }
                render()
            }
        }
        box.addView(textView(title, 15f, Color.WHITE))
        box.addView(valueView)
        box.addView(SeekBar(this).apply {
            this.max = max - min
            progress = (value - min).coerceIn(0, max - min)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, p: Int, fromUser: Boolean) {
                    val actual = p + min
                    valueView.text = "$actual$unit"
                    if (fromUser) onChange(actual)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return box
    }

    private fun choose(title: String, options: Array<String>, selected: Int, onPick: (Int) -> Unit) {
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setSingleChoiceItems(options, selected.coerceIn(0, options.lastIndex)) { dialog, which ->
                onPick(which)
                dialog.dismiss()
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun input(title: String, value: String, onDone: (String) -> Unit) {
        val edit = android.widget.EditText(this).apply {
            setText(value)
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setView(edit)
            .setPositiveButton("确定") { _, _ ->
                onDone(edit.text?.toString().orEmpty())
                render()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun textView(text: String, size: Float, color: Int): TextView = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color)
    }

    private fun rounded(color: Int, radiusDp: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp.toInt()).toFloat()
    }

    // ---------- 写入 ----------

    private fun write(block: (SharedPreferences.Editor) -> Unit) {
        val editor = prefs.edit()
        block(editor)
        editor.apply()
        StatusBarSettingsApplication.instance?.let { service ->
            runCatching {
                StatusBarSettingsApplication.publish(prefs, service.getRemotePreferences(REMOTE_PREFERENCE_GROUP))
            }
        }
        runCatching { contentResolver.notifyChange(StatusBarConfigProvider.CONTENT_URI, null) }
    }

    private fun restartSystemUi() {
        val ok = runCatching {
            Runtime.getRuntime().exec(arrayOf("su", "-c", "pkill -f com.android.systemui")).waitFor() == 0
        }.getOrDefault(false)
        Toast.makeText(this, if (ok) "已请求重启系统界面" else "需要 root 权限，请手动重启", Toast.LENGTH_SHORT).show()
    }

    // ---------- 文案 ----------

    private fun pageTitle(): String = when (page) {
        Page.STATUS_BAR -> "状态栏"
        Page.CONTROL_CENTER -> "控制中心"
        Page.ICON_LAYOUT -> "状态栏调整"
        Page.SIGNAL -> "状态栏信号自定义"
        Page.CLOCK -> "大时钟"
        Page.DUAL_SIM -> "双卡文本自定义"
    }

    private fun leftSlotEnabled(slot: String): Boolean =
        prefs.getString(KEY_STATUS_BAR_LEFT_ICONS_SLOTS, "zen").orEmpty().split(",").contains(slot)

    private fun secondsModeLabel(mode: Int): String = arrayOf("不显示", "长按显示", "始终显示").getOrElse(mode) { "不显示" }
    private fun durationLabel(seconds: Int): String = DURATION_LABELS[durationIndex(seconds)]
    private fun batteryPercentLabel(mode: Int): String = BATTERY_PERCENT_LABELS.getOrElse(mode) { "系统默认" }
    private fun topContentLabel(mode: Int): String = arrayOf("系统默认", "时钟", "信号").getOrElse(mode) { "系统默认" }
    private fun signalStyleLabel(style: Int): String = arrayOf("跟随状态栏", "iOS", "圆点信号").getOrElse(style) { "跟随状态栏" }
    private fun hdModeLabel(mode: Int): String = arrayOf("不隐藏", "隐藏 HD", "替换为真实数据网络类型").getOrElse(mode) { "不隐藏" }
    private fun carrierHideLabel(mode: Int): String =
        arrayOf("不隐藏", "隐藏卡1", "隐藏卡2", "隐藏非上网卡", "隐藏上网卡", "全部隐藏").getOrElse(mode) { "不隐藏" }
    private fun tile5gLabel(mode: Int): String =
        arrayOf("隐藏", "字重 Regular", "字重 Semi Bold", "字重 Black", "图形").getOrElse(mode) { "隐藏" }
    private fun networkTypeLabel(mode: Int): String = arrayOf("原始", "独立标签", "隐藏").getOrElse(mode) { "原始" }
    private fun signalHideLabel(mode: Int): String = arrayOf("显示", "仅独立标签", "隐藏").getOrElse(mode) { "显示" }
    private fun clockSubtitle(): String = "格式 ${prefs.getString(KEY_CONTROL_CENTER_CLOCK_FORMAT, "HH:mm")}"
    private fun dualSimSubtitle(): String {
        val a = prefs.getString(KEY_CONTROL_CENTER_SIGNAL_SIM1_LABEL, "").orEmpty().ifBlank { "1" }
        val b = prefs.getString(KEY_CONTROL_CENTER_SIGNAL_SIM2_LABEL, "").orEmpty().ifBlank { "2" }
        return "$a / $b"
    }
    private fun percentLabel(value: Int): String = if (value > 0) "+$value%" else "$value%"
    private fun signed(value: Float): String = if (value > 0) "+${value.toInt()}" else value.toInt().toString()
    private fun scalePercent(key: String): Int = (prefs.getFloat(key, 1f) * 100).toInt() - 100
    private fun durationIndex(seconds: Int): Int =
        DURATION_SECONDS.indexOfFirst { it >= seconds }.takeIf { it >= 0 } ?: 0

    private fun statusBarHeightPx(): Int = runCatching {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) resources.getDimensionPixelSize(id) else dp(28)
    }.getOrDefault(dp(28))

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private val DURATION_SECONDS = intArrayOf(30, 60, 180, 300, 600, 900, 1200, 1800, 3600)
        private val DURATION_LABELS = arrayOf("30秒", "1分钟", "3分钟", "5分钟", "10分钟", "15分钟", "20分钟", "30分钟", "60分钟")
        private val BATTERY_PERCENT_LABELS = arrayOf("系统默认", "显示百分比", "隐藏百分比")
        private const val BG = 0xFF000000.toInt()
        private const val CARD = 0xFF1C1C1E.toInt()
    }
}
