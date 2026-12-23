pluginManagement {
  repositories {
    maven {
      url = uri("https://maven.pkg.github.com/christiangroth/gradle-release-notes-plugin")
      credentials {
        username = providers.gradleProperty("gpr.user").orNull
          ?: System.getenv("GITHUB_ACTOR")
        password = providers.gradleProperty("gpr.token").orNull
          ?: System.getenv("GHCR_PAT")
      }
    }
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositories {
    maven {
      url = uri("https://maven.pkg.github.com/christiangroth/quarkus-starters")
      credentials {
        username = providers.gradleProperty("gpr.user").orNull
          ?: System.getenv("GITHUB_ACTOR")
        password = providers.gradleProperty("gpr.token").orNull
          ?: System.getenv("GHCR_PAT")
      }
    }
    mavenCentral()
  }
}

rootProject.name = "familywall"

include("adapter-in-starter")
include("adapter-in-web")
include("adapter-out-ical")
include("adapter-out-mongodb")
include("adapter-out-nextcloud")
include("adapter-out-grafana")
include("adapter-out-sample")
include("adapter-out-scheduler")
include("adapter-out-slack")
include("adapter-out-weather")
include("adapter-out-webpush")

include("application-quarkus")
include("domain-api")
include("domain-impl")
