plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.mobilesdklab.host"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.mobilesdklab.host"
        minSdk = 23
        targetSdk = 35
        versionCode = providers.gradleProperty("hostVersionCode").orElse("2").get().toInt()
        versionName = providers.gradleProperty("hostVersionName").orElse("1.1.0").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

val useMavenSdk = providers.gradleProperty("useMavenSdk").orElse("false").get().toBoolean()
val sdkVersion = providers.gradleProperty("feedbackSdkVersion").orElse("1.1.0").get()

dependencies {
    if (useMavenSdk) {
        implementation("dev.mobilesdklab:feedback-sdk:$sdkVersion")
    } else {
        implementation(project(":feedback-sdk"))
    }
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}

dependencies {
    debugImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
