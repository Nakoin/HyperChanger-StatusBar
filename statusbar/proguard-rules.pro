# libxposed 通过 java_init.list 反射加载入口类，保留入口与 hook 帮助类名。
-keep class btm.m.os4.statusbar.StatusBarHookModule { *; }
-keepclassmembers class btm.m.os4.statusbar.** { *; }
