plugins {
  id("kotlin-project")
}

dependencies {
  api(project(":domain-api"))
  implementation(libs.kotlinxSerializationJson)
  implementation(enforcedPlatform(libs.quarkusBom))
  implementation("io.quarkus:quarkus-arc")
}
