pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("androidx\\..*")
                includeGroup("com.google.testing.platform")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android(\\..*)?")
                includeGroupByRegex("androidx\\..*")
                includeGroup("com.google.testing.platform")
                includeGroupByRegex("com\\.google\\.mlkit(\\..*)?")
                includeGroup("com.google.android.gms")
                includeGroup("com.google.android.datatransport")
                includeGroup("com.google.android.odml")
                includeGroupByRegex("com\\.google\\.firebase(\\..*)?")
            }
        }
        mavenCentral()
    }
}
rootProject.name = "NastolkiCasePrototypes"
include(":app")
