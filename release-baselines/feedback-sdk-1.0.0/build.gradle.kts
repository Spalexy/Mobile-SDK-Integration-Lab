import org.gradle.api.publish.maven.MavenPublication

plugins {
    id("com.android.library") version "8.7.3"
    id("maven-publish")
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

// Frozen release 1.0.0 source snapshot. Keep this version fixed.
val releaseVersion = "1.0.0"
group = "dev.mobilesdklab"
version = releaseVersion

android {
    namespace = "dev.mobilesdklab.feedback"
    compileSdk = 35

    defaultConfig {
        minSdk = 23
        buildConfigField("String", "FEEDBACK_SDK_VERSION", "\"$releaseVersion\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    publishing {
        singleVariant("release")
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
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = "dev.mobilesdklab"
                artifactId = "feedback-sdk"
                version = releaseVersion
            }
        }
        repositories {
            maven {
                name = "local"
                url = uri(rootProject.layout.projectDirectory.dir("../../local-maven").asFile)
            }
        }
    }
}
