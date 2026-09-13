plugins {
  id("kotlin-project")
  alias(libs.plugins.allopen)
  alias(libs.plugins.quarkus)
}

dependencies {
  implementation(project(":adapter-in-scheduler"))
  implementation(project(":adapter-in-starter"))
  implementation(project(":adapter-in-web"))
  implementation(project(":adapter-out-config"))
  implementation(project(":adapter-out-ical"))
  implementation(project(":adapter-out-mongodb"))
  implementation(project(":adapter-out-scheduler"))
  implementation(project(":adapter-out-slack"))
  implementation(project(":domain-impl"))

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
}

tasks.withType<Test> {
  systemProperty("java.util.logging.manager", "org.jboss.logmanager.LogManager")
  testLogging {
    showStandardStreams = true
    exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
  }
}

// jline (pulled in transitively via kotlin-scripting-jsr223 for kotlinc's interactive REPL, never used by JSR223
// script evaluation) ships native-image metadata that's inconsistent across its own sub-artifacts and breaks the
// native build with "Could not find reflection configuration resource ... jline-terminal/reflection-config.json".
// Excluding it on the single `implementation(...)` declaration in domain-impl isn't enough - Quarkus resolves its
// own AppModel for native-image augmentation from the full configuration graph, so the exclusion needs to apply to
// every configuration of the actual native-image-building module to reliably propagate.
configurations.all {
  exclude(group = "org.jline")
}

allOpen {
  annotation("jakarta.ws.rs.Path")
  annotation("jakarta.enterprise.context.ApplicationScoped")
  annotation("io.quarkus.test.junit.QuarkusTest")
}
