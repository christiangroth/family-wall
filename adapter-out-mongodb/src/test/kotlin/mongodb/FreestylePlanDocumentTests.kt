package de.chrgroth.familywall.adapter.out.mongodb

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class FreestylePlanDocumentTests {

  @Test
  fun `evaluations defaults to empty list for documents persisted before the evaluations field existed`() {
    val document = FreestylePlanDocument()

    assertThat(document.evaluations).isEmpty()
  }

  @Test
  fun `evaluation label, matchType and matchValue default to null for documents persisted before those fields existed`() {
    val document = FreestylePlanEvaluationDocument()

    assertThat(document.label).isNull()
    assertThat(document.matchType).isNull()
    assertThat(document.matchValue).isNull()
  }
}
