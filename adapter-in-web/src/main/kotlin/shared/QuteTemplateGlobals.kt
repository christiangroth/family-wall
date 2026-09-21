package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.qute.TemplateGlobal
import org.eclipse.microprofile.config.ConfigProvider

// `appName` is referenced directly in the `{#title}` slot override of nearly every checked page template, and
// `appBuildVersion` directly in login.html's `{#appVersion}` override (not just inside layout.html's own default
// content) - both need to be globally known variables rather than data set at runtime via AppTemplateGlobals'
// TemplateInstanceInitializer, which checked templates can't see at build time. @TemplateGlobal only supports
// static members, so this reads config directly instead of via CDI.
@TemplateGlobal
fun appName(): String = ConfigProvider.getConfig().getValue("quarkus.application.name", String::class.java)

@TemplateGlobal
fun appBuildVersion(): String = ConfigProvider.getConfig().getValue("quarkus.application.version", String::class.java)
