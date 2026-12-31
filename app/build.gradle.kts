import java.util.Properties
import org.gradle.api.GradleException
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// 发布签名配置位于仓库根目录（已被 .gitignore 忽略）。debug 构建与单元测试不依赖该文件。
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val releaseSigningKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
val missingReleaseSigningKeys = releaseSigningKeys.filter { keystoreProperties.getProperty(it).isNullOrBlank() }
val hasReleaseSigning = missingReleaseSigningKeys.isEmpty()

android {
    namespace = "com.jianji.ledger"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jianji.ledger"
        minSdk = 29
        targetSdk = 37
        versionCode = 10
        versionName = "1.0.9"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "UPDATE_API_URL",
            "\"https://github.com/znp-star/JianZhang/releases/latest/download/update.json\"",
        )
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = false
        }
    }

    buildTypes {
        release {
            // 未配置签名时保持为空，由 validateReleaseSigning 在 release 构建前明确失败，不静默回退 debug 签名。
            signingConfig = signingConfigs.findByName("release")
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

    androidResources {
        // 模型（onnx）与词表（txt）以未压缩方式打包，便于运行时按长度校验与直接 mmap 读取。
        noCompress += listOf("onnx", "txt")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// 仅在 release 构建链路执行签名校验；缺少 keystore.properties 时明确失败，且不影响 debug 构建与单元测试。
val validateReleaseSigning by tasks.registering {
    group = "verification"
    description = "校验发布签名配置 keystore.properties 是否齐全"
    doLast {
        if (!keystorePropertiesFile.isFile) {
            throw GradleException("缺少发布签名配置 keystore.properties（应位于仓库根目录，包含 storeFile/storePassword/keyAlias/keyPassword）")
        }
        if (!hasReleaseSigning) {
            throw GradleException("缺少发布签名配置 keystore.properties：缺少字段 ${missingReleaseSigningKeys.joinToString()}")
        }
        val storeFile = file(keystoreProperties.getProperty("storeFile"))
        if (!storeFile.isFile) {
            throw GradleException("缺少发布签名配置 keystore.properties：storeFile 指向的 keystore 不存在（$storeFile）")
        }
    }
}

tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    dependsOn(validateReleaseSigning)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    // 离线语音识别运行时（Apache-2.0，官方 AAR，版本与校验值见 docs/voice-assets.md）
    implementation(files("libs/sherpa-onnx.aar"))

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
