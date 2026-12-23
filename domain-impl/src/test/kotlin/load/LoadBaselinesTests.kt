package de.chrgroth.familywall.domain.load

import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class LoadBaselinesTests {
  @Test
  fun `has no baseline without values`() {
    assertThat(baselineOf(emptyList())).isNull()
  }

  @Test
  fun `single value is median and range`() {
    assertThat(baselineOf(listOf(7))).isEqualTo(DashboardBaseline(7, 7, 7))
  }

  @Test
  fun `two values interpolate and round half up`() {
    assertThat(baselineOf(listOf(4, 1))).isEqualTo(DashboardBaseline(median = 3, p25 = 2, p75 = 3))
  }

  @Test
  fun `eight values give median and quartiles independent of order`() {
    assertThat(baselineOf(listOf(8, 1, 7, 2, 6, 3, 5, 4))).isEqualTo(DashboardBaseline(median = 5, p25 = 3, p75 = 6))
  }

  @Test
  fun `fewer than eight values use what is there`() {
    assertThat(baselineOf(listOf(10, 0, 5))).isEqualTo(DashboardBaseline(median = 5, p25 = 3, p75 = 8))
  }

  @Test
  fun `equal values collapse the range`() {
    assertThat(baselineOf(List(8) { 4 })).isEqualTo(DashboardBaseline(4, 4, 4))
  }
}
