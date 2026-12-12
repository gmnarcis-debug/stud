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
  }
}

rootProject.name = "Student Suite"

include(":app")
include(":core:common")
include(":core:database")
include(":core:designsystem")
include(":core:storage")
include(":core:export")
include(":core:security")
include(":feature:home")
include(":feature:notes")
include(":feature:presentation")
include(":feature:documents")
include(":feature:spreadsheet")
include(":feature:pdf")
include(":feature:planner")
include(":feature:calculator")
include(":feature:study")
include(":feature:files")
include(":feature:settings")
