plugins {
  id("kotlin-project")
  alias(libs.plugins.allopen)
}

dependencies {
  implementation(project(":domain-api"))

  api(enforcedPlatform(libs.quarkusBom))
  api("io.quarkus:quarkus-qute")
  api("io.quarkus:quarkus-rest-jackson")
  api("io.quarkus:quarkus-rest-qute")
  api("io.quarkus:quarkus-security")
  api("io.quarkus:quarkus-web-dependency-locator")
  implementation("io.quarkus:quarkus-micrometer")

  implementation(libs.bootstrap)
  implementation(libs.bootstrapIcons)
  implementation(libs.marked)
}

// Qute's @MessageBundle resolves `{param}` placeholders in properties files via reflection on
// Kotlin method parameter names, which requires javac-style parameter metadata in the bytecode.
kotlin {
  compilerOptions {
    javaParameters = true
  }
}

// Bundle qualifiers to pseudo-localize, matching the `messages/<qualifier>_de.properties` files (see
// the @MessageBundle interfaces under src/main/kotlin/i18n).
val pseudoLocaleBundleQualifiers = listOf("msg", "family", "calendar", "plan", "admin", "monitoring", "user")
val pseudoLocaleOutputDir = layout.buildDirectory.dir("generated/resources/pseudoLocale")

sourceSets {
  main {
    resources {
      srcDir(pseudoLocaleOutputDir)
    }
  }
}

tasks {
  // Generates the "Underscore" QA pseudo-locale (`xx`) from the German properties: every non-whitespace
  // character becomes `__`, `{param}` placeholders are preserved untouched, and whitespace is kept as-is.
  // Regenerated on every build so it can never drift out of sync with the German source of truth, and is
  // only reachable in the UI for users with the MONITORING role (see AppTemplateGlobals).
  val generatePseudoLocaleMessages by registering {
    val sourceDir = layout.projectDirectory.dir("src/main/resources/messages")
    val outputDir = pseudoLocaleOutputDir.map { it.dir("messages") }
    inputs.dir(sourceDir)
    outputs.dir(outputDir)

    doLast {
      val outDir = outputDir.get().asFile
      outDir.mkdirs()
      pseudoLocaleBundleQualifiers.forEach { qualifier ->
        val deFile = sourceDir.file("${qualifier}_de.properties").asFile
        if (deFile.exists()) {
          File(outDir, "${qualifier}_xx.properties").bufferedWriter(Charsets.UTF_8).use { writer ->
            deFile.forEachLine(Charsets.UTF_8) { line ->
              val trimmed = line.trim()
              val separatorIndex = line.indexOf('=')
              val pseudoLocalizedLine = if (trimmed.isEmpty() || trimmed.startsWith("#") || separatorIndex < 0) {
                line
              } else {
                line.substring(0, separatorIndex + 1) + pseudoLocalize(line.substring(separatorIndex + 1))
              }
              writer.write(pseudoLocalizedLine)
              writer.newLine()
            }
          }
        }
      }
    }
  }

  val syncDocsMd by registering(Sync::class) {
    mustRunAfter(rootProject.tasks.named("releasenotesCopyToSources"))
    from(rootProject.layout.projectDirectory.dir("docs/arc42")) {
      include("arc42.md")
      into("arc42")
    }
    from(rootProject.layout.projectDirectory.dir("docs/adr")) {
      include("*.md")
      exclude("0000-template.md")
      into("adr")
    }
    from(rootProject.layout.projectDirectory.dir("docs/releasenotes")) {
      include("RELEASENOTES.md")
      into("releasenotes")
    }
    from(rootProject.layout.projectDirectory.dir("docs/coding-guidelines")) {
      include("*.md")
      into("coding-guidelines")
    }
    into(layout.projectDirectory.dir("src/main/resources/docs"))
  }

  named("processResources") {
    dependsOn(syncDocsMd, generatePseudoLocaleMessages)
  }
}

allOpen {
  annotation("jakarta.ws.rs.Path")
  annotation("jakarta.enterprise.context.ApplicationScoped")
}

// Replaces every non-whitespace character in a German message value with `__` for the "Underscore"
// pseudo-locale, keeping the content of `{param}` placeholders and all whitespace untouched.
fun pseudoLocalize(value: String): String {
  val result = StringBuilder(value.length)
  var placeholderDepth = 0
  for (c in value) {
    when {
      c == '{' -> { placeholderDepth++; result.append(c) }
      c == '}' -> { placeholderDepth = maxOf(0, placeholderDepth - 1); result.append(c) }
      placeholderDepth > 0 -> result.append(c)
      c.isWhitespace() -> result.append(c)
      else -> result.append("__")
    }
  }
  return result.toString()
}

