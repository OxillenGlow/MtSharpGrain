pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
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
rootProject.name = "MtSharpGrain"
include(":app")
include(":platform-desktop")
include(":platform-android")

val playAssets = findProject(":platform-android") != null &&
    providers.gradleProperty("jmePlayAssets").map { it.toBooleanStrict() }.getOrElse(false)
if (findProject(":platform-desktop") != null || playAssets) {
    include(":game-assets")
    if (playAssets) project(":game-assets").buildFileName = "play.gradle.kts"
}
