package de.chrgroth.familywall.adapter.out.mongodb

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FreestylePlanDocumentTests {

  @Test
  fun `evaluations defaults to empty list for documents persisted before the evaluations field existed`() {
    val document = FreestylePlanDocument()

    assertThat(document.evaluations).isEmpty()
  }
}
