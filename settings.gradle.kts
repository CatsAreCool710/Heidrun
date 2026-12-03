pluginManagement {
    // R8 9.5.34 in place of the 9.5.29 that AGP 9.5.3 brings: 9.5.29 and earlier compile the chat
    // screen's check of its nullable TourTarget as a test of the wrong register, so the release
    // build crashed on start (1.8.4-dev.1253). Drop this once AGP brings 9.5.34 or later; the
    // mapping file's compiler_version line says which R8 built it.
    buildscript {
        repositories { google() }
        dependencies { classpath("com.android.tools:r8:9.5.34") }
    }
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

rootProject.name = "Heidrun"
include(":app")
