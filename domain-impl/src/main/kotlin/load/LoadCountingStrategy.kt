package de.chrgroth.familywall.domain.load

import de.chrgroth.familywall.domain.model.load.LoadItem
import jakarta.enterprise.context.ApplicationScoped

/** Decides how much one item adds to the load of its day. Exchange it to weigh items later, e.g. by event duration. */
fun interface LoadCountingStrategy {
  fun weight(item: LoadItem): Int
}

/** Every timed event and every due TODO counts as one. */
@ApplicationScoped
class UnitWeightCountingStrategy : LoadCountingStrategy {
  override fun weight(item: LoadItem): Int = 1
}
