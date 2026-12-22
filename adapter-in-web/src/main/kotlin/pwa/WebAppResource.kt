package de.chrgroth.familywall.adapter.`in`.web

import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.core.Response
import org.eclipse.microprofile.config.inject.ConfigProperty

// Serves the web app manifest and the service worker. Both are public (the browser fetches them without a session) and
// are served here instead of as static files to control content type and caching: they must never stick in the HTTP
// cache, otherwise a new release would not be picked up. The service worker gets the build version as its cache
// version, so every release starts with a fresh app shell cache and drops the old one.
@Path("/")
@ApplicationScoped
@Suppress("Unused")
class WebAppResource(
  @param:ConfigProperty(name = "quarkus.application.version") private val appVersion: String,
) {

  private val manifest: String = readResource(MANIFEST_RESOURCE)
  private val serviceWorker: String = readResource(SERVICE_WORKER_RESOURCE).replace(VERSION_PLACEHOLDER, appVersion)

  @GET
  @Path("manifest.webmanifest")
  fun manifest(): Response = uncached(manifest, MANIFEST_MEDIA_TYPE)

  @GET
  @Path("sw.js")
  fun serviceWorker(): Response =
    Response.fromResponse(uncached(serviceWorker, JAVASCRIPT_MEDIA_TYPE))
      .header(SERVICE_WORKER_ALLOWED_HEADER, "/")
      .build()

  private fun uncached(body: String, mediaType: String): Response =
    Response.ok(body, mediaType)
      .header("Cache-Control", "no-cache")
      .build()

  companion object {
    const val MANIFEST_MEDIA_TYPE = "application/manifest+json; charset=utf-8"
    const val JAVASCRIPT_MEDIA_TYPE = "text/javascript; charset=utf-8"
    const val SERVICE_WORKER_ALLOWED_HEADER = "Service-Worker-Allowed"
    private const val MANIFEST_RESOURCE = "pwa/manifest.webmanifest"
    private const val SERVICE_WORKER_RESOURCE = "pwa/sw.js"
    private const val VERSION_PLACEHOLDER = "__APP_VERSION__"

    private fun readResource(path: String): String =
      checkNotNull(Thread.currentThread().contextClassLoader.getResourceAsStream(path)) { "Missing resource $path" }
        .use { it.readBytes().toString(Charsets.UTF_8) }
  }
}
