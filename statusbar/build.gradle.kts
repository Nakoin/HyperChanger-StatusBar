// SPDX-License-Identifier: AGPL-3.0-or-later
// Copyright 2026 btm_m
// HyperChanger 状态栏能力的独立模块：可单独出包，不依赖主模块代码。

plugins {
    id("com.android.application")
}

// CI 里由 workflow 把 secrets 解码成 statusbar/keystore.jks，本地构建时该文件不存在则自动跳过签名。
val ciKeystore = file("keystore.jks")

android {
    namespace = "btm.m.os4.statusbarassistant"
    compileSdk = 37

    defaultConfig {
        applicationId = "btm.m.os4.statusbarassistant"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (ciKeystore.exists()) {
            create("ci") {
                storeFile = ciKeystore
                storePassword = System.getenv("STATUS_BAR_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("STATUS_BAR_KEY_ALIAS")
                keyPassword = System.getenv("STATUS_BAR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (ciKeystore.exists()) signingConfig = signingConfigs.getByName("ci")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (ciKeystore.exists()) signingConfig = signingConfigs.getByName("ci")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            resources.directories.add("src/main/resources")
        }
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
            excludes += "**"
        }
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
    // 专注模式设置存储需要 XposedService 类型；PathParser 用于状态栏 zen 图标绘制。
    implementation("io.github.libxposed:service:102.0.0")
    implementation("androidx.core:core-ktx:1.17.0")
}
