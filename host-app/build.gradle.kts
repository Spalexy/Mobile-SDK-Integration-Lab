plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val useMavenSdk = providers.gradleProperty("useMavenSdk").orElse("false").get().toBoolean()
val sdkVersion = providers.gradleProperty("feedbackSdkVersion").orElse("1.1.0").get()
val hostVersionCode = providers.gradleProperty("hostVersionCode").orElse("2").get()
val hostVersionName = providers.gradleProperty("hostVersionName").orElse("1.1.0").get()

android {
    namespace = "dev.mobilesdklab.host"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.mobilesdklab.host"
        minSdk = 23
        targetSdk = 35
        versionCode = hostVersionCode.toInt()
        versionName = hostVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "EXPECTED_HOST_VERSION", "\"$hostVersionName\"")
        buildConfigField("int", "EXPECTED_HOST_VERSION_CODE", hostVersionCode)
        buildConfigField("String", "EXPECTED_SDK_VERSION", "\"$sdkVersion\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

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
