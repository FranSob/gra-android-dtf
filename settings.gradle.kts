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
    }
}
rootProject.name = "gra-android-dtf"
// :game is the whole game as an Android library, so the DTF Math app can include it later; :app is a thin launcher for testing.
include(":game", ":app")
