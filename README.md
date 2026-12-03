# HyperChanger 状态栏独立模块

从 [ColdP/HyperChanger](https://github.com/ColdP/HyperChanger)（AGPL-3.0）里把**状态栏 Hook** 整块剥离出来，做成可独立编译、独立安装的 Xposed 模块 APK。构建走 GitHub Actions，不在本地装 Android SDK。

## 1. 这个模块包含什么

| 能力 | 源文件 | 说明 |
| --- | --- | --- |
| 状态栏图标尺寸/间距 | `StatusBarHooks.kt` | `StatusBarIconView` / `MiuiStatusBatteryContainer` / `MiuiStatusIconContainer` 的测量与布局改写 |
| 电池百分比与样式 | `StatusBarHooks.kt` | `BatteryMeterView` 的 `mStoreRealStyle` 重放与文字模式 |
| 双排/堆叠信号 | `StatusBarHooks.kt` | 独立信号容器注入（`stackedMobileDualContainerId`） |
| 网络制式文字 | `StatusBarHooks.kt` | 5G-A 收缩、位置、边距、缩放、加粗、自定义文本 |
| 左侧图标槽位 | `StatusBarLeftIconsSettings.kt` | `MiuiPhoneStatusBarPolicy` 槽位目录与启用掩码 |
| 秒显示 | `StatusBarSecondsHook.kt` | 时钟秒级刷新 |
| 图标导入替换 | `StatusBarIconImport.kt` | 从 ZIP 导入 SystemUI 图标资源覆盖 |
| 状态栏可见性 | `StatusBarVisibilityHook.kt` | `View.setVisibility` 按资源名隐藏运营商/网络制式/WiFi 标准等 |
| 专注模式状态栏图标 | `ControlCenterFocusModeSettings.kt` | `zen` 槽位动态图标 |

## 2. 目录结构

```
HyperChanger-StatusBar/
├── .github/workflows/build-statusbar.yml   # CI：出 debug APK（可选 release 签名）
├── build.gradle.kts                        # AGP 9.2.1
├── settings.gradle.kts                     # 只 include :statusbar
├── gradle/wrapper/                         # Gradle 9.6.1
└── statusbar/
    ├── build.gradle.kts                    # applicationId btm.m.os4.statusbar
    └── src/main/
        ├── AndroidManifest.xml
        ├── resources/META-INF/xposed/      # java_init.list / module.prop / scope.list
        └── java/btm/m/os4/statusbar/
            ├── StatusBarHookModule.kt      # 独立 Xposed 入口
            ├── StatusBarHooks.kt           # 主体（3822 行，原样搬运）
            ├── StatusBarVisibilityHook.kt  # 从 installStatusBarVisibilityHook 剥离的纯状态栏分支
            ├── StatusBarKeys.kt            # 从 HookSettings.kt 抽出的 21 个状态栏键
            ├── ModuleLogger.kt             # 精简日志（去掉日志落盘仓库）
            ├── HookModuleLogger.kt
            ├── ModuleSafetySettings.kt     # 精简安全策略（去掉设置页存储）
            ├── HookModuleSafety.kt
            ├── OsCompatibility.kt
            └── StatusBar*Settings.kt / ControlCenterFocusModeSettings.kt / LogoDrawableLoader.kt
```

## 3. 关键设计

1. **包名替换**：`btm.m.os4.systemuihook` → `btm.m.os4.statusbar`，与原模块同装不冲突（各自 APK 独立 ClassLoader）。
2. **偏好共享**：`REMOTE_PREFERENCE_GROUP = "hyper_system_ui_hook"` 保持不变，所有键值与原模块一致，两个模块可共用同一份配置；卸掉主模块也能单独跑。
3. **依赖注入不改**：`StatusBarHooks` 原本就通过构造参数接收 `XposedModule`、`hookDeoptimized`、`readInstanceField`、`readInheritedField` 和各 key，独立入口 `StatusBarHookModule` 把这些原样实现，主体逻辑零改动。
4. **可见性 Hook 裁剪**：原 `installStatusBarVisibilityHook` 一个函数里混了控制中心编辑按钮、迷你窗（通知）逻辑，这里只保留状态栏资源名分支，CC/通知相关整段去掉。
5. **日志与安全设施精简**：`ModuleLogger` 去掉 `ModuleLogRepository` 落盘（省掉 256 行 + 文件写权限依赖），`ModuleSafetySettings` 去掉设置页存储写回，只保留 `ModuleSafetyRuntime.allows(SafetySection.STATUS_BAR)`。

## 4. 构建（GitHub Actions）

推上去后自动触发；也可手动 `workflow_dispatch`。

```bash
git init
git add .
git commit -m "feat: standalone status bar hook module"
gh repo create HyperChanger-StatusBar --private --source=. --remote=origin --push
gh run watch
```

产物：Actions → 运行记录 → Artifacts → `statusbar-debug`（`statusbar/build/outputs/apk/debug/*.apk`）。

需要签名 release 包时，先塞四个 secret，再手动触发：

```bash
gh secret set STATUS_BAR_KEYSTORE_BASE64 < <(base64 -w0 keystore.jks)
gh secret set STATUS_BAR_KEYSTORE_PASSWORD
gh secret set STATUS_BAR_KEY_ALIAS
gh secret set STATUS_BAR_KEY_PASSWORD
gh workflow run "Build StatusBar Module"
```

## 5. 安装与生效

1. 装 APK，在 LSPosed / libxposed 管理器里启用本模块。
2. 作用域只需勾 `com.android.systemui`（`miui.systemui.plugin` 可选，用于插件侧图标导入）。
3. 重启 SystemUI 或重启手机。

## 6. 许可证

AGPL-3.0-or-later，版权归原作者 btm_m。分发/改造需保留同一许可证。

## 构建结果（2026-12-03）

| 项 | 值 |
| --- | --- |
| 仓库 | https://github.com/mariusarva/HyperChanger-StatusBar（private） |
| 运行 | [#47025816488](https://github.com/mariusarva/HyperChanger-StatusBar/actions/runs/47025816488) ✓ success |
| 耗时 | 3m46s |
| 产物 | `statusbar-debug.apk` 6.72 MB（6,994,252 B） |
| SHA-256 | `84375bc053237bf8842eb0002217538591d675a0c8763d607136eb08a3c4d9da` |
| 本地副本 | `/storage/emulated/0/MT2/mcp/产物/测试版/hyperchanger-statusbar-1.0.0-debug.apk` |

APK 结构核对：`META-INF/xposed/java_init.list` → `btm.m.os4.statusbar.StatusBarHookModule`；`module.prop` min/target API 102；`scope.list` = `com.android.systemui` + `miui.systemui.plugin`；4 个 dex；APK Signing Block 已签名；manifest 包名 `btm.m.os4.statusbar`。

CI 踩过的两个坑（已在 workflow 里修掉）：

1. `android-actions/setup-android@v3` 会执行 `sdkmanager tools`，新建 cmdline-tools 上没有 legacy `tools` 包 → 改成手动下载 commandlinetools 再装 platform/build-tools。
2. 独立模块缺少两个依赖：`io.github.libxposed:service:102.0.0`（`XposedService` 类型）与 `androidx.core:core-ktx`（`PathParser` 画 zen 图标）；`tr()` 在 hook 进程没有语言表，加了 `LanguageCompat.kt` 直接返回中文兜底。
