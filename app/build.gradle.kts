import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.plugin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

androidComponents {
    onVariants { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val generateStrings = tasks.register<GenerateStringsTask>("generate${variantName}Strings") {
            resourcesDir.set(layout.projectDirectory.dir("src/main/localization"))
            packageName.set("com.app.ralaunch.strings.generated")
        }
        variant.sources.kotlin?.addGeneratedSourceDirectory(generateStrings, GenerateStringsTask::outputDir)
    }
}

android {
    namespace = "com.app.ralaunch"
    compileSdk = 37
    ndkVersion = "30.0.16248370"
    defaultConfig {
        applicationId = "com.app.ralaunch"
        minSdk = 28
        targetSdk = 37
        versionCode = 5
        versionName = "3.0.0"

        externalNativeBuild {
            cmake {
                arguments("-DANDROID_STL=c++_shared")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("../core/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    // 临时只针对真机 arm64-v8a 编译
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = true
            isMinifyEnabled = false
            isJniDebuggable = true
        }

        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = false // TODO: 修复类重复后启用 R8

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            externalNativeBuild {
                cmake {
                    arguments("-DCMAKE_BUILD_TYPE=Release")
                }
            }
        }
    }

    buildFeatures {
        aidl = true
        prefab = true
        compose = true
        buildConfig = true
    }

    androidResources {
        // 内置运行时通过 AssetManager.openFd 直接随机读取 APK 中的 ZIP。
        noCompress += listOf("tar.gz", "tar.xz", "xz", "zip")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    // KSP 处理器（@FlowJsonConfig 代码生成）
    ksp(project(":ksp:jsonconfig-processor"))
    // KSP 处理器（@Snapshoter 深拷贝快照代码生成）
    ksp(project(":ksp:snapshoter-processor"))

    // 本地 JAR/AAR 依赖
    implementation(files("../external/libs/libSystem.Security.Cryptography.Native.Android.jar"))
    implementation(files("../external/libs/fmod.jar"))
    implementation(files("../external/libs/fishnet-release.aar"))

    // AndroidX 核心库
    implementation(libs.core.ktx)
    implementation(libs.appcompat)
    implementation(libs.activity)

    // Kotlin 扩展
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.runtime)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.compose.markdown)
    implementation(libs.navigation.compose)
    implementation(libs.colorpicker.compose)
    debugImplementation(libs.compose.ui.tooling)

    // 第三方工具库
    implementation(libs.konfetti)
    implementation(libs.android.svg)
    implementation(libs.mozilla.rhino)
    implementation(libs.snakeyaml)
    implementation(libs.lz4)

    // Compressor / Decompressor
    implementation(libs.commons.compress)
    implementation(libs.xz)

    implementation(libs.material.kolor)
    implementation(libs.timber)

    // 测试依赖
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.robolectric)
}
