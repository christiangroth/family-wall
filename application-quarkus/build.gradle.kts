plugins {
  id("kotlin-project")
  alias(libs.plugins.allopen)
  alias(libs.plugins.quarkus)
}

dependencies {
  implementation(project(":adapter-in-starter"))
  implementation(project(":adapter-in-web"))
  implementation(project(":adapter-out-ical"))
  implementation(project(":adapter-out-mongodb"))
  implementation(project(":adapter-out-nextcloud"))
  implementation(project(":adapter-out-grafana"))
  implementation(project(":adapter-out-sample"))
  implementation(project(":adapter-out-scheduler"))
  implementation(project(":adapter-out-slack"))
  implementation(project(":adapter-out-weather"))
  implementation(project(":adapter-out-webpush"))
  implementation(project(":domain-impl"))

  implementation(libs.quarkusStartersDomainApi)
  implementation(libs.quarkusStartersDomainImpl)
  implementation(libs.quarkusStartersAdapterOutPersistenceMongodb)

  implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")

  api(enforcedPlatform(libs.quarkusBom))
  implementation("io.quarkus:quarkus-arc")
  implementation("io.quarkus:quarkus-kotlin")
  implementation("io.quarkus:quarkus-smallrye-health")
  implementation("io.quarkus:quarkus-micrometer-registry-prometheus")
  implementation("io.quarkus:quarkus-logging-json")
  implementation("io.quarkus:quarkus-container-image-docker")

  testImplementation("io.quarkus:quarkus-junit5")
  testImplementation("io.quarkus:quarkus-junit5-mockito")
  testImplementation("io.quarkus:quarkus-test-security")
  testImplementation("io.rest-assured:rest-assured")
  testImplementation("io.quarkus:quarkus-mongodb-client")
}

tasks.withType<Test> {
  systemProperty("java.util.logging.manager", "org.jboss.logmanager.LogManager")
  testLogging {
    showStandardStreams = true
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
  }
}

allOpen {
  annotation("jakarta.ws.rs.Path")
  annotation("jakarta.enterprise.context.ApplicationScoped")
  annotation("io.quarkus.test.junit.QuarkusTest")
}
