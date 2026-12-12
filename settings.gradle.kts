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

rootProject.name = "CamStage"

include(":app")
include(":core:model")
include(":core:theme")
include(":core:storage")
include(":engine:renderer")
include(":engine:audio")
include(":engine:recorder")
include(":feature:projects")
include(":feature:editor")
include(":feature:stage")
include(":feature:settings")
