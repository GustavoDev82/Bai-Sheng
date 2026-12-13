plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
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

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    // JSON serialization (Gson) — transitive via :core:data
    // Explicit for app-level use
    implementation("com.google.code.gson:gson:2.12.1")
    implementation("com.google.android.material:material:1.12.0")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}

tasks.register<Copy>("copyDebugApk") {
    dependsOn("assembleDebug")

    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))

    into(layout.buildDirectory.dir("outputs/apk/bai-sheng"))

    rename {
        "Bai-Sheng.apk"
    }
}
