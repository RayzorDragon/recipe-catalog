rootProject.name = "RecipeCatalog"

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

include(":app:androidApp")
include(":app:data")
include(":app:designsystem")
include(":app:feature:account")
include(":app:feature:recipes")
include(":app:feature:settings")
include(":app:platform")
include(":app:shared")
include(":app:testing")
include(":architecture-test")
include(":core")
include(":server")
include(":tools:translations")
