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

rootProject.name = "MusicStreamingApp"

// App module
include(":app")

// Core modules
include(":core:core-common")
include(":core:core-model")
include(":core:core-network")
include(":core:core-database")
include(":core:core-datastore")
include(":core:core-providers")
include(":core:core-media")
include(":core:core-ui")
include(":core:core-designsystem")

// Feature modules
include(":feature:feature-auth")
include(":feature:feature-home")
include(":feature:feature-library")
include(":feature:feature-player")
include(":feature:feature-jam")
include(":feature:feature-playlists")
include(":feature:feature-downloads")
include(":feature:feature-favorites")
include(":feature:feature-lyrics")
include(":feature:feature-share")
include(":feature:feature-settings")
include(":feature:feature-widget")

// Provider modules
include(":provider:provider-api")
include(":provider:provider-navidrome")
include(":provider:provider-jellyfin")
include(":provider:provider-local")
