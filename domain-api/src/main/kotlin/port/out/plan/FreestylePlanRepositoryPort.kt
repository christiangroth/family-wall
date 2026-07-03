package de.chrgroth.familywall.domain.port.out.plan

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanId

interface FreestylePlanRepositoryPort {
  fun findById(id: FreestylePlanId): FreestylePlan?
  fun findByFamilyId(familyId: FamilyId): List<FreestylePlan>
  fun save(plan: FreestylePlan)
  fun delete(id: FreestylePlanId)
}
