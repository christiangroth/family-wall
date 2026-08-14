package de.chrgroth.familywall.domain.port.out.webmetrics

import de.chrgroth.familywall.domain.model.webmetrics.HttpResponseStats

interface WebMetricsPort {
  fun getResponseStats(): List<HttpResponseStats>
}
