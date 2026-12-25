plugins {
    id("com.android.application")
}

android {
    namespace = "com.jianji.ledger.probe"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jianji.ledger.probe"
        minSdk = 29
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0"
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
}
