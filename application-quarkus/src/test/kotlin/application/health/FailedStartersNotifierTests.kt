package de.chrgroth.familywall.application.quarkus.health

import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.quarkus.starters.domain.Starter
import de.chrgroth.quarkus.starters.domain.port.`in`.ExecutionPort
import de.chrgroth.quarkus.starters.domain.port.`in`.ExecutionStatus
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import jakarta.enterprise.inject.Instance
import org.junit.jupiter.api.Test

class FailedStartersNotifierTests {

  private val executions: ExecutionPort = mockk()
  private val notificationPort: NotificationPort = mockk()

  @Test
  fun `only failed starters are reported`() {
    val starters: Instance<Starter> = mockk {
      every { iterator() } answers { mutableListOf(starter("ok"), starter("broken"), starter("pending")).iterator() }
    }
    every { executions.lastStatus("ok") } returns ExecutionStatus.SUCCEEDED
    every { executions.lastStatus("broken") } returns ExecutionStatus.FAILED
    every { executions.lastStatus("pending") } returns ExecutionStatus.PENDING
    justRun { notificationPort.notifyStarterFailed(any()) }

    FailedStartersNotifier(starters, executions, notificationPort).notifyFailedStarters()

    verify(exactly = 1) { notificationPort.notifyStarterFailed(any()) }
    verify { notificationPort.notifyStarterFailed("broken") }
  }

  private fun starter(starterId: String): Starter = mockk { every { id } returns starterId }
}
