package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import org.bson.Document

@ApplicationScoped
class NextcloudRepositoryAdapter(
  private val documents: NextcloudConnectionDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : NextcloudRepositoryPort {
  override fun find(ownerId: UserId): NextcloudConnection? = metrics.timed("nextcloud.find") { documents.findById(ownerId.value)?.let { decode(Document.parse(it.payload), ownerId) } }
  override fun save(connection: NextcloudConnection) { metrics.timed("nextcloud.save") {
    val doc = NextcloudConnectionDocument().also { it.ownerId = connection.ownerId.value; it.payload = encode(connection).toJson() }
    documents.mongoCollection().replaceOne(Filters.eq("_id", connection.ownerId.value), doc, ReplaceOptions().upsert(true))
  } }
  override fun delete(ownerId: UserId) { metrics.timed("nextcloud.delete") { documents.deleteById(ownerId.value) } }

  private fun encode(value: NextcloudConnection) = Document("serverUrl", value.serverUrl)
    .append("loginName", value.loginName).append("encryptedAppPassword", value.encryptedAppPassword)
    .append("status", value.status.name).append("loginPollToken", value.loginPollToken)
    .append("loginPollEndpoint", value.loginPollEndpoint).append("loginUrl", value.loginUrl)
    .append("defaultRole", value.defaultRole.name)
    .append("calendars", value.calendars.map { assignment ->
      Document("uri", assignment.calendar.uri).append("name", assignment.calendar.name).append("color", assignment.calendar.color)
        .append("components", assignment.calendar.components.toList()).append("shared", assignment.calendar.shared)
        .append("ctag", assignment.calendar.ctag).append("syncToken", assignment.calendar.syncToken)
        .append("role", assignment.role.name).append("alwaysPrivate", assignment.alwaysPrivate)
    })

  private fun decode(doc: Document, ownerId: UserId): NextcloudConnection {
    val calendars = (doc["calendars"] as? List<*>)?.mapNotNull { item -> (item as? Document)?.let { row ->
      CalendarAssignment(
        DiscoveredCalendar(row.getString("uri"), row.getString("name"), row.getString("color"), (row["components"] as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty(), row.getBoolean("shared", false), row.getString("ctag"), row.getString("syncToken")),
        CalendarRole.valueOf(row.getString("role")), row.getBoolean("alwaysPrivate", false),
      )
    } }.orEmpty()
    return NextcloudConnection(ownerId, doc.getString("serverUrl"), doc.getString("loginName"), doc.getString("encryptedAppPassword"), NextcloudStatus.valueOf(doc.getString("status")), doc.getString("loginPollToken"), doc.getString("loginPollEndpoint"), doc.getString("loginUrl"), calendars, NewCalendarRole.valueOf(doc.getString("defaultRole")))
  }
}
