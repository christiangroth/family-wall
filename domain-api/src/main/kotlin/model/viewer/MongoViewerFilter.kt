package __BASE_PACKAGE__.domain.model.viewer

data class MongoViewerFilter(
  val field: String,
  val operator: MongoViewerFilterOperator,
  val value: String,
)
