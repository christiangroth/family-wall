plugins {
  id("kotlin-project")
}

dependencies {
  api(project(":domain-api"))

  implementation(enforcedPlatform(libs.quarkusBom))
  implementation("io.quarkus:quarkus-arc")
  implementation("io.quarkus:quarkus-micrometer")
  implementation("io.quarkus:quarkus-vertx")
  // jline (pulled in transitively for kotlinc's interactive REPL, not needed for JSR223 script evaluation) ships
  // native-image metadata that's inconsistent across its own sub-artifacts (jline-terminal vs. jline-terminal-jna/
  // -jni/-jansi reference each other's reflection-config.json at mismatched versions) and breaks the native build
  // with "Could not find reflection configuration resource ... jline-terminal/reflection-config.json".
  implementation("org.jetbrains.kotlin:kotlin-scripting-jsr223") {
    exclude(group = "org.jline")
  }
}
