plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.grx.exclusive.ipc"
    compileSdk = 35
    defaultConfig { minSdk = 30 }
    buildFeatures { aidl = true }

    lint {
        abortOnError = false
        warningsAsErrors = true
    }
}
