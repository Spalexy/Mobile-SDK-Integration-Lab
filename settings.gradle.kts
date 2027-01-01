pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            name = "LocalMaven"
            url = uri(settingsDir.resolve("local-maven"))
        }
    }
}

rootProject.name = "MobileSdkIntegrationLab"
include(":host-app", ":feedback-sdk")
