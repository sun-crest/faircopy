package faircopy.project;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

public final class PortalSiteLookup implements PortalSites {

  private final DSLContext dsl;

  public PortalSiteLookup(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public Optional<PortalSite> resolve(String hostLabel) {
    if (hostLabel == null || hostLabel.isBlank()) {
      return Optional.empty();
    }
    String label = hostLabel.trim().toLowerCase(Locale.ROOT);
    var row =
        dsl.select(
                Columns.uuid("project", "org_id"),
                Columns.uuid("project", "id"),
                Columns.text("project_portal", "display_name"),
                Columns.uuid("project_portal", "logo_attachment_id"),
                Columns.text("project_portal", "primary_color"),
                Columns.uuid("product_version", "id"),
                Columns.text("product_version", "label"),
                Columns.time("product_version", "published_at"))
            .from(Columns.table("project"))
            .join(Columns.table("project_portal"))
            .on(Columns.uuid("project_portal", "project_id").eq(Columns.uuid("project", "id")))
            .and(Columns.uuid("project_portal", "org_id").eq(Columns.uuid("project", "org_id")))
            .join(Columns.table("organization"))
            .on(Columns.uuid("organization", "id").eq(Columns.uuid("project", "org_id")))
            .leftJoin(Columns.table("product_version"))
            .on(
                Columns.uuid("product_version", "id")
                    .eq(Columns.uuid("project", "latest_version_id")))
            .and(Columns.uuid("product_version", "org_id").eq(Columns.uuid("project", "org_id")))
            .and(Columns.uuid("product_version", "project_id").eq(Columns.uuid("project", "id")))
            .where(Columns.text("project", "host_label").eq(label))
            .and(Columns.time("project", "deleted_at").isNull())
            .and(Columns.time("project", "host_disabled_at").isNull())
            .and(Columns.time("organization", "deleted_at").isNull())
            .and(Columns.time("organization", "banned_at").isNull())
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    OffsetDateTime publishedAt = row.get(Columns.time("product_version", "published_at"));
    UUID latestId = publishedAt == null ? null : row.get(Columns.uuid("product_version", "id"));
    String latestLabel =
        publishedAt == null ? null : row.get(Columns.text("product_version", "label"));
    return Optional.of(
        new PortalSite(
            new OrgId(row.get(Columns.uuid("project", "org_id"))),
            row.get(Columns.uuid("project", "id")),
            row.get(Columns.text("project_portal", "display_name")),
            row.get(Columns.uuid("project_portal", "logo_attachment_id")),
            row.get(Columns.text("project_portal", "primary_color")),
            latestId,
            latestLabel));
  }

  @Override
  public Optional<PortalVersion> publishedByLabel(OrgId orgId, UUID projectId, String label) {
    if (label == null || label.isBlank()) {
      return Optional.empty();
    }
    var row =
        dsl.select(Columns.uuid("id"), Columns.text("label"))
            .from(Columns.table("product_version"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("project_id").eq(projectId))
            .and(Columns.text("label").eq(label))
            .and(Columns.time("published_at").isNotNull())
            .fetchOne();
    if (row == null) {
      return Optional.empty();
    }
    return Optional.of(
        new PortalVersion(row.get(Columns.uuid("id")), row.get(Columns.text("label"))));
  }

  @Override
  public List<PortalVersion> publishedVersions(OrgId orgId, UUID projectId) {
    return dsl.select(Columns.uuid("id"), Columns.text("label"))
        .from(Columns.table("product_version"))
        .where(Columns.uuid("org_id").eq(orgId.value()))
        .and(Columns.uuid("project_id").eq(projectId))
        .and(Columns.time("published_at").isNotNull())
        .orderBy(Columns.time("created_at").asc())
        .fetch(
            row -> new PortalVersion(row.get(Columns.uuid("id")), row.get(Columns.text("label"))));
  }
}
