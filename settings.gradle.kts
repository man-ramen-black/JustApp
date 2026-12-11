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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "JustApp"
include(":app")
include(":core")
include(":feature:pokerogue")
include(":test")
include(":feature:floatingbutton")
include(":feature:calculator")
include(":feature:sleeproutine")
include(":feature:chiikawaplayer")
include(":feature:tvremote")
include(":feature:appinstallnotification")
include(":feature:studypopup")
include(":feature:usagetimer")
include(":feature:todo")
include(":feature:usagelog")
include(":feature:dday")
