plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.jgcampus.app"
    // compileSdk 37.2：Miuix 0.9.5-rc05 的 AAR 元数据要求（android.newDsl=false 下用字符串版本）
    compileSdkVersion("android-37.2")

    defaultConfig {
        applicationId = "com.jgcampus.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 15
        versionName = "0.5.10"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":core"))

    // Compose 基础（BOM 统一版本；Miuix 0.9.5-rc05 需要 2026.11 起的 Compose）
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // 生命周期
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")

    // 网络（OkHttp + Cookie 会话）+ HTML 解析
    implementation("com.squareup.okhttp3:okhttp:5.5.0")
    implementation("org.jsoup:jsoup:1.18.1")

    // 协程
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // 偏好存储（DataStore）+ 加密凭据存储
    implementation("androidx.datastore:datastore-preferences:1.2.1")
    implementation("androidx.security:security-crypto:1.1.0")

    // 二维码渲染（扫码登录）
    implementation("com.google.zxing:core:3.5.3")

    // 后台调度（调课轮询 / 晨间课程通知）
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // 液态玻璃效果库（Kotlin 2.4.10 编译的 KMP 库，minSdk 21）
    implementation("io.github.kyant0:backdrop:2.0.1")
    // backdrop 以 implementation 发布 shapes（Capsule 等形状），需显式引入
    implementation("io.github.kyant0:shapes:1.2.1")

    // Miuix 0.9.5-rc05：菜单/弹层等组件
    implementation("top.yukonga.miuix.kmp:miuix-glass-android:0.9.5-rc05")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.5-rc05")
    implementation("top.yukonga.miuix.kmp:miuix-icons-symbol-android:0.9.5-rc05")
    // 弹层返回处理需要编译期可见（miuix-glass 以 implementation 引入该库）
    implementation("androidx.navigationevent:navigationevent-compose:1.2.0")

    testImplementation("junit:junit:4.13.2")
    // kotlin.test 断言（与 core 一致）；框架自动落到 junit4
    testImplementation(kotlin("test"))
    // org.json 在 JVM 单测里是 Android 桩（not mocked），用真实实现替换
    testImplementation("org.json:json:20240303")
}
