package de.chrgroth.familywall.domain.port.`in`.mongoviewer

import de.chrgroth.familywall.domain.model.viewer.MongoViewerFilter
import de.chrgroth.familywall.domain.model.viewer.MongoViewerResult

interface MongoViewerPort {
  fun getViewer(
    collection: String?,
    filters: List<MongoViewerFilter>,
    sortField: String?,
    sortDesc: Boolean,
    page: Int,
    pageSize: Int,
  ): MongoViewerResult
}
