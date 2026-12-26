package de.chrgroth.familywall.adapter.out.scheduler

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class SchedulerInfoAdapterTests {
  @Test
  fun `schedule expressions show their value instead of the placeholder`() {
    assertThat(SchedulerInfoAdapter.resolve("\${family-wall.test.not-configured:5m}")).isEqualTo("5m")
    assertThat(SchedulerInfoAdapter.resolve("0 30 2 * * ?")).isEqualTo("0 30 2 * * ?")
  }
}
