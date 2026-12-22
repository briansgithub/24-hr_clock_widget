pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "24-hr-clock-hub"

// Shared pure-Kotlin domain, math, sync, and visual-style module
include(":shared")

// Cross-platform Compose Multiplatform Desktop widget
include(":desktop")

// Include the Android App
include(":app")
project(":app").projectDir = file("android/app")

// Include Python as a module for visibility in IDE
include(":python")
project(":python").projectDir = file("python")
