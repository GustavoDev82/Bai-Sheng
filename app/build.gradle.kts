plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.grx.exclusive"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.grx.exclusive"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // Test configuration
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = false
    }

    // Lint configuration
    lint {
        abortOnError = false
        warningsAsErrors = true
        checkReleaseBuilds = false
        textReport = true
        htmlReport = true
    }
}

dependencies {
    implementation(project(":core:ipc"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:shizuku"))
    implementation(project(":feature:overlay"))
    implementation(project(":feature:bsse"))

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.espresso.core)
}

tasks.register<Copy>("copyDebugApk") {
    dependsOn("assembleDebug")

    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))

    into(layout.buildDirectory.dir("outputs/apk/bai-sheng"))

    rename {
        "Bai-Sheng.apk"
    }
}
