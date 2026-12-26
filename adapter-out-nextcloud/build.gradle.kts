plugins { id("kotlin-project") }

dependencies {
  api(project(":domain-api"))
  implementation(project(":adapter-out-ical"))
  implementation(enforcedPlatform(libs.quarkusBom))
  implementation("io.quarkus:quarkus-arc")
  implementation("io.quarkus:quarkus-jackson")
}
