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
        maven { url = java.net.URI("https://jitpack.io") }
    }
}

rootProject.name = "HcmcBusTracker"

include(":app")
include(":core-model")
include(":core-network")
include(":core-database")
include(":core-designsystem")
include(":core-routing")
include(":core-location")
include(":core-updater")
include(":feature-journey")
include(":feature-search")
include(":feature-route")
include(":feature-prediction")
include(":feature-map")
include(":feature-compare")
