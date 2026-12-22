package de.chrgroth.familywall.adapter.out.grafana

import com.fasterxml.jackson.databind.ObjectMapper
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class GrafanaClientAdapterTests {
  @Test
  fun `parses recorded Prometheus vector response`() {
    val fixture = javaClass.getResource("/prometheus-vector.json")!!.readText()
    val values = GrafanaClientAdapter(ObjectMapper()).parseQueryValues(fixture)

    assertThat(values).hasSize(2)
    assertThat(values.values).containsExactlyInAnyOrder(0.0, 1.0)
  }

  @Test
  fun `empty or missing vector is treated as no data`() {
    assertThat(GrafanaClientAdapter(ObjectMapper()).parseQueryValues("""{"status":"success","data":{"result":[]}}""")).isEmpty()
  }
}
