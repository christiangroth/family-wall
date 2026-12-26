package de.chrgroth.familywall.adapter.`in`.web

import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import org.eclipse.microprofile.config.ConfigProvider
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.equalTo
import org.hamcrest.CoreMatchers.hasItem
import org.hamcrest.CoreMatchers.not
import org.junit.jupiter.api.Test

@QuarkusTest
class WebAppTests {

  @Test
  fun `manifest is public, uncached and describes the installable dashboard app`() {
    given().`when`().get("/manifest.webmanifest").then()
      .statusCode(200)
      .contentType(containsString("application/manifest+json"))
      .header("Cache-Control", "no-cache")
      .body("name", equalTo("Family Wall"))
      .body("short_name", equalTo("Family Wall"))
      .body("start_url", equalTo("/ui/dashboard"))
      .body("scope", equalTo("/"))
      .body("display", equalTo("standalone"))
      .body("theme_color", equalTo("#0b0d11"))
      .body("background_color", equalTo("#0b0d11"))
      .body("icons.sizes", hasItem("192x192"))
      .body("icons.sizes", hasItem("512x512"))
      .body("icons.purpose", hasItem("maskable"))
      // iOS cannot use SVG for home screen icons and then shows none; only PNG icons are listed.
      .body("icons.type", not(hasItem("image/svg+xml")))
  }

  @Test
  fun `manifest icons, apple touch icon and offline hint are public`() {
    listOf("/icons/icon-192.png", "/icons/icon-512.png", "/icons/icon-maskable-192.png", "/icons/icon-maskable-512.png", "/apple-touch-icon.png",
      "/apple-touch-icon-precomposed.png")
      .forEach { icon -> given().`when`().get(icon).then().statusCode(200).contentType(containsString("image/png")) }
    given().`when`().get("/offline.html").then()
      .statusCode(200)
      .contentType(containsString("text/html"))
      .body(containsString("data-testid=\"offline-hint\""))
    given().`when`().get("/sw-register.js").then()
      .statusCode(200)
      .body(containsString("navigator.serviceWorker.register('/sw.js'"))
  }

  @Test
  fun `service worker is public, uncached, root scoped and versioned with the build`() {
    val version = ConfigProvider.getConfig().getValue("quarkus.application.version", String::class.java)

    given().`when`().get("/sw.js").then()
      .statusCode(200)
      .contentType(containsString("text/javascript"))
      .header("Cache-Control", "no-cache")
      .header(WebAppResource.SERVICE_WORKER_ALLOWED_HEADER, "/")
      .body(containsString("var VERSION = '$version';"))
      .body(not(containsString("__APP_VERSION__")))
  }

  @Test
  fun `service worker leaves api calls, login and non GET requests to the network`() {
    given().`when`().get("/sw.js").then()
      .statusCode(200)
      .body(containsString("request.method !== 'GET'"))
      .body(containsString("""var NEVER_HANDLED_PATH = /^\/(api|q|login|logout)(\/|${'$'})|"""))
  }

  @Test
  fun `service worker loads scripts and styles from the network first so a release is visible right away`() {
    given().`when`().get("/sw.js").then()
      .statusCode(200)
      .body(containsString("""var CODE_PATH = /\.(js|css)${'$'}/;"""))
      .body(containsString("event.respondWith(networkFirst(request));"))
  }

  @Test
  fun `service worker shows push notifications and opens the app on click`() {
    given().`when`().get("/sw.js").then()
      .statusCode(200)
      .body(containsString("self.addEventListener('push'"))
      .body(containsString("self.registration.showNotification("))
      .body(containsString("self.addEventListener('notificationclick'"))
      .body(containsString("self.clients.openWindow(url)"))
  }

  @Test
  fun `shared layout carries manifest, icons and iOS web app meta tags`() {
    given().`when`().get("/").then()
      .statusCode(200)
      .body(containsString("""<link rel="manifest" href="/manifest.webmanifest">"""))
      .body(containsString("""<link rel="apple-touch-icon" sizes="180x180" href="/apple-touch-icon.png">"""))
      .body(containsString("""<meta name="apple-mobile-web-app-capable" content="yes">"""))
      .body(containsString("""<meta name="apple-mobile-web-app-status-bar-style" content="default">"""))
      .body(containsString("""<meta name="apple-mobile-web-app-title" content="Family Wall">"""))
      .body(containsString("""<meta name="theme-color" content="#e9ecf1" media="(prefers-color-scheme: light)">"""))
      .body(containsString("""<script src="/sw-register.js" defer></script>"""))
  }
}
