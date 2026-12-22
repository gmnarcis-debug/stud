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
    // Official Myket repository (in-app billing SDK)
    maven("https://maven.myket.ir") {
      content { includeGroup("ir.myket") }
    }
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