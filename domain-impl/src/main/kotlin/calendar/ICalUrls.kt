package de.chrgroth.familywall.domain.calendar

/** URL handling shared by every place a user links an iCal feed (family and personal calendars). */
object ICalUrls {

  private const val WEBCAL_SCHEME = "webcal://"

  // webcal:// is a client convention (Google/Apple secret feed links); the feed itself is always served over HTTPS
  fun normalize(url: String): String {
    val trimmed = url.trim()
    return if (trimmed.startsWith(WEBCAL_SCHEME, ignoreCase = true)) "https://" + trimmed.substring(WEBCAL_SCHEME.length) else trimmed
  }

  fun isHttp(normalizedUrl: String): Boolean = normalizedUrl.startsWith("http://") || normalizedUrl.startsWith("https://")
}
