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

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
    // On-device Bengali OCR engine (Tesseract 5.5.1, Apache-2.0). Only published on JitPack.
    maven {
      url = uri("https://jitpack.io")
      content { includeGroup("cz.adaptech.tesseract4android") }
    }
  }
}

rootProject.name = "WardVoterSearch"

include(":app")
