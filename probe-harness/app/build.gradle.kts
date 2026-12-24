plugins {
    id("com.android.application")
}

android {
    namespace = "com.jianji.ledger.harness"
    compileSdk = 37

    defaultConfig {
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    flavorDimensions += "target"
    productFlavors {
        create("wechat") {
            dimension = "target"
            applicationId = "com.tencent.mm"
        }
        create("alipay") {
            dimension = "target"
            applicationId = "com.eg.android.AlipayGphone"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
