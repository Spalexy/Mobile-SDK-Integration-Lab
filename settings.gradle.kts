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
        google {
            content {
                excludeGroup("dev.mobilesdklab")
            }
        }
        mavenCentral {
            content {
                excludeGroup("dev.mobilesdklab")
            }
        }
        maven {
            name = "LocalMaven"
            url = uri(settingsDir.resolve("local-maven"))
            content {
                includeGroup("dev.mobilesdklab")
            }
        }
    }
}

rootProject.name = "MobileSdkIntegrationLab"
include(":host-app", ":feedback-sdk")
