package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.domain.model.user.User
import io.quarkus.qute.TemplateExtension
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import java.time.Instant as JavaInstant

@TemplateExtension
@Suppress("Unused")
object TemplateFormattingExtensions {

  @JvmStatic
  fun username(user: User): String = user.username.value

  private val DATETIME_FORMATTER by lazy { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()) }
  private val DATETIME_SHORT_FORMATTER by lazy { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault()) }

  private const val SECONDS_PER_MINUTE = 60L

  @JvmStatic
  fun formatted(value: Long): String = String.format(Locale.US, "%,d", value).replace(",", ".")

  @JvmStatic
  fun formatted(value: Int): String = String.format(Locale.US, "%,d", value).replace(",", ".")

  @JvmStatic
  fun formatted(instant: Instant): String = DATETIME_FORMATTER.format(instant.toJavaInstant())

  @JvmStatic
  fun formatted(instant: JavaInstant): String = DATETIME_FORMATTER.format(instant)

  @JvmStatic
  fun formattedShort(instant: Instant): String = DATETIME_SHORT_FORMATTER.format(instant.toJavaInstant())

  /** Exposes Kotlin's `Instant.toEpochMilliseconds()` top-level extension function as a template member (Qute can't see top-level extension functions). */
  @JvmStatic
  fun toEpochMilliseconds(instant: Instant): Long = instant.toEpochMilliseconds()

  @JvmStatic
  fun formattedDuration(durationSeconds: Long): String {
    val minutes = durationSeconds / SECONDS_PER_MINUTE
    val seconds = durationSeconds % SECONDS_PER_MINUTE
    return "%d:%02d".format(minutes, seconds)
  }
}
