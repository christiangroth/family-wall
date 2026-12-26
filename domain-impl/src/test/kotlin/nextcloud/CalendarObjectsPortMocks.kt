package de.chrgroth.familywall.domain.nextcloud

import arrow.core.Either
import arrow.core.right
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import io.mockk.every
import io.mockk.mockk

/** A mocked port whose batch call answers through the single [CalendarObjectsPort.fetch] stubs, so tests can keep stubbing per calendar. */
fun calendarObjectsPortMock(): CalendarObjectsPort = mockk<CalendarObjectsPort>().also { port ->
  every { port.fetchAll(any(), any()) } answers {
    val connection = firstArg<NextcloudConnection>()
    val loaded = secondArg<List<FetchRequest>>().associateWith { request ->
      when (val result = port.fetch(connection, request.calendarHref, request.kind, request.range)) {
        is Either.Left -> return@answers result
        is Either.Right -> result.value
      }
    }
    loaded.right()
  }
}
