package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class CalendarEventDocumentRepository : PanacheMongoRepositoryBase<CalendarEventDocument, String>
