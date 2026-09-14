package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationMatchType
import de.chrgroth.familywall.domain.model.plan.FreestylePlanId
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

class FreestylePlanRepositoryAdapterTests {

  private val planDocumentRepository: FreestylePlanDocumentRepository = mockk()
  private val mongoQueryMetrics: MongoQueryMetrics = mockk()
  private val adapter = FreestylePlanRepositoryAdapter(planDocumentRepository, mongoQueryMetrics)

  private fun document() = FreestylePlanDocument().also {
    it.id = UUID.randomUUID().toString()
    it.familyId = UUID.randomUUID().toString()
    it.name = "Wochenplan"
    it.weekCount = 1
    it.dailyStart = "08:00"
    it.dailyEnd = "20:00"
    it.weekdays = emptyList()
    it.events = emptyList()
  }

  @Test
  fun `findById maps legacy evaluations that only have a title to a text match on that title`() {
    val legacyEvaluation = FreestylePlanEvaluationDocument().also {
      it.id = UUID.randomUUID().toString()
      it.title = "Fußball"
    }
    val doc = document().also { it.evaluations = listOf(legacyEvaluation) }
    every { mongoQueryMetrics.timed(any(), any<() -> Any?>()) } answers { secondArg<() -> Any?>().invoke() }
    every { planDocumentRepository.findById(doc.id) } returns doc

    val found = adapter.findById(FreestylePlanId(doc.id))!!

    assertThat(found.evaluations).hasSize(1)
    val evaluation = found.evaluations.single()
    assertThat(evaluation.id).isEqualTo(FreestylePlanEvaluationId(legacyEvaluation.id))
    assertThat(evaluation.label).isEqualTo("Fußball")
    assertThat(evaluation.matchType).isEqualTo(FreestylePlanEvaluationMatchType.TEXT)
    assertThat(evaluation.matchValue).isEqualTo("Fußball")
  }

  @Test
  fun `findById maps current evaluations using label, matchType and matchValue as is`() {
    val evaluation = FreestylePlanEvaluationDocument().also {
      it.id = UUID.randomUUID().toString()
      it.label = "Fußball"
      it.matchType = "COLOR"
      it.matchValue = "#1db954"
    }
    val doc = document().also { it.evaluations = listOf(evaluation) }
    every { mongoQueryMetrics.timed(any(), any<() -> Any?>()) } answers { secondArg<() -> Any?>().invoke() }
    every { planDocumentRepository.findById(doc.id) } returns doc

    val found = adapter.findById(FreestylePlanId(doc.id))!!

    val mapped = found.evaluations.single()
    assertThat(mapped.label).isEqualTo("Fußball")
    assertThat(mapped.matchType).isEqualTo(FreestylePlanEvaluationMatchType.COLOR)
    assertThat(mapped.matchValue).isEqualTo("#1db954")
  }
}
