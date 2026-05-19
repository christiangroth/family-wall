package __BASE_PACKAGE__.domain.port.`in`.mongoviewer

import __BASE_PACKAGE__.domain.model.viewer.MongoViewerFilter
import __BASE_PACKAGE__.domain.model.viewer.MongoViewerResult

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
