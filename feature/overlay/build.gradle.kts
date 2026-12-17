plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.grx.exclusive.overlay"
    compileSdk = 35
    defaultConfig { minSdk = 30 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        warningsAsErrors = true
    }
}

dependencies {
    implementation(project(":core:shizuku"))
    implementation(project(":core:ipc"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":feature:bsse"))

    testImplementation(kotlin("test"))
    testImplementation(libs.junit)
}
