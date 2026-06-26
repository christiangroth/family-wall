package de.chrgroth.familywall.adapter.`in`.web.calendar

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.port.out.calendar.CalendarRefreshPort
import io.smallrye.mutiny.Multi
import io.smallrye.mutiny.subscription.MultiEmitter
import jakarta.enterprise.context.ApplicationScoped
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

const val EVENTS_CHANGED = "events-changed"

@ApplicationScoped
class CalendarSseAdapter : CalendarRefreshPort {

  private val emittersByFamily = ConcurrentHashMap<String, CopyOnWriteArrayList<MultiEmitter<in String>>>()

  fun stream(familyId: FamilyId): Multi<String> = Multi.createFrom().emitter { emitter ->
    emittersByFamily.getOrPut(familyId.value) { CopyOnWriteArrayList() }.add(emitter)
    emitter.onTermination {
      emittersByFamily.computeIfPresent(familyId.value) { _, list ->
        list.remove(emitter)
        list.takeIf { it.isNotEmpty() }
      }
    }
  }

  override fun notifyEventsChanged(familyId: FamilyId) {
    emittersByFamily[familyId.value]?.forEach { runCatching { it.emit(EVENTS_CHANGED) } }
  }
}
