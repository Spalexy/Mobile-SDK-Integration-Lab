import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("com.android.library")
    id("maven-publish")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// This source tree is SDK 1.1.0. Release 1.0.0 is published from the frozen baseline snapshot.
val sdkVersion = "1.1.0"
group = "dev.mobilesdklab"
version = sdkVersion

android {
    namespace = "dev.mobilesdklab.feedback"
    compileSdk = 35

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "FEEDBACK_SDK_VERSION", "\"$sdkVersion\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    publishing {
        singleVariant("release")
    }
    testOptions { targetSdk = 35 }
    testBuildType = "uiTest"

    buildTypes {
        create("uiTest") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
        }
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
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("com.ibm.icu:icu4j:76.1")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    // Older transitive Espresso versions use an InputManager API removed in Android 17.
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    add("uiTestImplementation", "androidx.compose.ui:ui-test-manifest")
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = "dev.mobilesdklab"
                artifactId = "feedback-sdk"
                version = sdkVersion
            }
        }
        repositories {
            maven {
                name = "local"
                url = uri(rootProject.layout.projectDirectory.dir("local-maven"))
            }
        }
    }
}
