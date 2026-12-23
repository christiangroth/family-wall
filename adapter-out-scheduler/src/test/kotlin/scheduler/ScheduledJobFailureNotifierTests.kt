package de.chrgroth.familywall.adapter.out.scheduler

import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import io.quarkus.scheduler.FailedExecution
import io.quarkus.scheduler.ScheduledExecution
import io.quarkus.scheduler.Trigger
import org.junit.jupiter.api.Test

class ScheduledJobFailureNotifierTests {

  private val notificationPort: NotificationPort = mockk()
  private val notifier = ScheduledJobFailureNotifier(notificationPort)

  @Test
  fun `failed execution is reported with job id and exception message`() {
    justRun { notificationPort.notifyScheduledJobFailed(any(), any()) }

    notifier.onFailedExecution(FailedExecution(execution("load-history"), IllegalStateException("Nextcloud unreachable")))

    verify { notificationPort.notifyScheduledJobFailed("load-history", "Nextcloud unreachable") }
  }

  @Test
  fun `exception without message is reported with its type`() {
    justRun { notificationPort.notifyScheduledJobFailed(any(), any()) }

    notifier.onFailedExecution(FailedExecution(execution("load-history"), NullPointerException()))

    verify { notificationPort.notifyScheduledJobFailed("load-history", "NullPointerException") }
  }

  private fun execution(jobId: String): ScheduledExecution {
    val jobTrigger: Trigger = mockk { every { id } returns jobId }
    return mockk { every { trigger } returns jobTrigger }
  }
}
