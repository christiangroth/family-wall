package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.MonitoringMessages
import io.quarkus.qute.Location
import io.quarkus.qute.Template
import io.quarkus.qute.TemplateInstance
import io.quarkus.security.Authenticated
import jakarta.enterprise.context.ApplicationScoped
import jakarta.ws.rs.GET
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType

data class ReleaseNotesGroupView(
  val id: String,
  val title: String,
  val dateRange: String,
  val versionsLabel: String,
  val markdownContent: String,
  val expanded: Boolean,
)

/**
 * Renders `docs/releasenotes/RELEASENOTES.md` as a grouped accordion instead of the generic markdown viewer
 * used by [DocsFileResource]. This literal path is matched by JAX-RS in preference to the templated
 * `/docs/{subdir}/{filename}` path, so it takes over rendering for this specific file only.
 *
 * Kept open to any authenticated user (not role-restricted) because the version number in the navbar links
 * here for every user, not just admins/monitoring users.
 */
@Path("/docs/releasenotes/RELEASENOTES.md")
@ApplicationScoped
@Suppress("Unused")
class ReleaseNotesResource(
  @param:Location("release-notes.html")
  private val releaseNotesTemplate: Template,
  private val messages: MonitoringMessages,
  private val httpResponseMetrics: HttpResponseMetrics,
) {

  @GET
  @Authenticated
  @Produces(MediaType.TEXT_HTML)
  fun releaseNotes(): TemplateInstance = httpResponseMetrics.timed("page.docs.release-notes") {
    val content = DocsUtils.readMarkdown("docs/releasenotes/RELEASENOTES.md")
      ?: throw NotFoundException("Release notes not found")
    val groups = ReleaseNotesParser.groupByMinorVersion(ReleaseNotesParser.parse(content))
    releaseNotesTemplate.instance()
      .data("groups", groups.mapIndexed { index, group -> toView(group, expanded = index < EXPANDED_GROUP_COUNT) })
  }

  private fun toView(group: ReleaseNotesMinorGroup, expanded: Boolean): ReleaseNotesGroupView {
    val dateRange = if (group.fromDate == group.toDate) group.toDate else "${group.fromDate} – ${group.toDate}"
    val versionCount = group.versions.size
    val versions = group.versions.joinToString(", ") { "v$it" }
    val versionsLabel = if (versionCount == 1) {
      messages.monitoringReleaseNotesVersionsLabelSingular(versions)
    } else {
      messages.monitoringReleaseNotesVersionsLabelPlural(versionCount, versions)
    }
    return ReleaseNotesGroupView(
      id = "release-notes-group-${group.minorVersion.replace(".", "-")}",
      title = "v${group.minorVersion}",
      dateRange = dateRange,
      versionsLabel = versionsLabel,
      markdownContent = toMarkdown(group),
      expanded = expanded,
    )
  }

  private fun toMarkdown(group: ReleaseNotesMinorGroup): String {
    val sections = mutableListOf<String>()
    if (group.highlights.isNotEmpty()) sections.add(group.highlights.joinToString("\n") { "* $it" })
    if (group.breakingChanges.isNotEmpty()) sections.add("### Breaking Changes\n" + group.breakingChanges.joinToString("\n") { "* $it" })
    if (group.features.isNotEmpty()) sections.add("### New Features\n" + group.features.joinToString("\n") { "* $it" })
    if (group.bugfixes.isNotEmpty()) sections.add("### Bugfixes / Chore\n" + group.bugfixes.joinToString("\n") { "* $it" })
    return sections.joinToString("\n\n")
  }

  companion object {
    private const val EXPANDED_GROUP_COUNT = 3
  }
}
