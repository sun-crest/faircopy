package faircopy.content.published;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import faircopy.org.AuthorNames;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

public final class SnapshotDocuments implements PublishedDocuments {

  private final DSLContext dsl;

  public SnapshotDocuments(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public List<PublishedPage> list(OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly) {
    return pages(orgId, projectId, versionId, publicOnly, null);
  }

  @Override
  public Optional<PublishedPage> find(OrgId orgId, UUID projectId, UUID versionId, UUID nodeId) {
    return pages(orgId, projectId, versionId, false, nodeId).stream().findFirst();
  }

  @Override
  public boolean hasPublicContent(OrgId orgId, UUID projectId, UUID versionId) {
    return dsl.fetchExists(
        dsl.selectOne()
            .from(Columns.table("node_snapshot"))
            .join(Columns.table("node"))
            .on(Columns.uuid("node", "id").eq(Columns.uuid("node_snapshot", "node_id")))
            .and(Columns.uuid("node", "org_id").eq(Columns.uuid("node_snapshot", "org_id")))
            .where(Columns.uuid("node_snapshot", "org_id").eq(orgId.value()))
            .and(Columns.uuid("node_snapshot", "project_id").eq(projectId))
            .and(Columns.uuid("node_snapshot", "version_id").eq(versionId))
            .and(Columns.text("node", "visibility").eq("public")));
  }

  private List<PublishedPage> pages(
      OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly, UUID nodeId) {
    var query =
        dsl.select(
                Columns.uuid("node_snapshot", "node_id"),
                Columns.text("node_snapshot", "title"),
                Columns.text("node_snapshot", "slug"),
                Columns.text("node_snapshot", "body"),
                Columns.integer("node_snapshot", "sort"),
                Columns.text("node", "visibility"),
                Columns.uuid("author_membership", "user_id"),
                Columns.text("author_user", "display_name"))
            .from(Columns.table("node_snapshot"))
            .join(Columns.table("node"))
            .on(Columns.uuid("node", "id").eq(Columns.uuid("node_snapshot", "node_id")))
            .and(Columns.uuid("node", "org_id").eq(Columns.uuid("node_snapshot", "org_id")))
            .leftJoin(Columns.table("org_membership").as("author_membership"))
            .on(Columns.uuid("author_membership", "org_id").eq(Columns.uuid("node", "org_id")))
            .and(
                Columns.uuid("author_membership", "user_id").eq(Columns.uuid("node", "created_by")))
            .leftJoin(Columns.table("app_user").as("author_user"))
            .on(Columns.uuid("author_user", "id").eq(Columns.uuid("node", "created_by")))
            .where(Columns.uuid("node_snapshot", "org_id").eq(orgId.value()))
            .and(Columns.uuid("node_snapshot", "project_id").eq(projectId))
            .and(Columns.uuid("node_snapshot", "version_id").eq(versionId))
            .and(Columns.text("node", "kind").eq("page"));
    if (nodeId != null) {
      query = query.and(Columns.uuid("node_snapshot", "node_id").eq(nodeId));
    }
    if (publicOnly) {
      query = query.and(Columns.text("node", "visibility").eq("public"));
    }
    return query
        .orderBy(
            Columns.integer("node_snapshot", "sort").asc(),
            Columns.text("node_snapshot", "slug").asc())
        .fetch(SnapshotDocuments::mapPage);
  }

  @Override
  public List<PublishedGroup> groups(
      OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly) {
    var query =
        dsl.select(
                Columns.uuid("node_snapshot", "node_id"),
                Columns.text("node_snapshot", "title"),
                Columns.text("node_snapshot", "slug"),
                Columns.integer("node_snapshot", "sort"),
                Columns.text("node", "visibility"))
            .from(Columns.table("node_snapshot"))
            .join(Columns.table("node"))
            .on(Columns.uuid("node", "id").eq(Columns.uuid("node_snapshot", "node_id")))
            .and(Columns.uuid("node", "org_id").eq(Columns.uuid("node_snapshot", "org_id")))
            .where(Columns.uuid("node_snapshot", "org_id").eq(orgId.value()))
            .and(Columns.uuid("node_snapshot", "project_id").eq(projectId))
            .and(Columns.uuid("node_snapshot", "version_id").eq(versionId))
            .and(Columns.text("node", "kind").eq("api_group"));
    if (publicOnly) {
      query = query.and(Columns.text("node", "visibility").eq("public"));
    }
    return query
        .orderBy(
            Columns.integer("node_snapshot", "sort").asc(),
            Columns.text("node_snapshot", "slug").asc())
        .fetch(
            row ->
                new PublishedGroup(
                    row.get(Columns.uuid("node_snapshot", "node_id")),
                    row.get(Columns.text("node_snapshot", "title")),
                    row.get(Columns.text("node_snapshot", "slug")),
                    row.get(Columns.integer("node_snapshot", "sort")),
                    row.get(Columns.text("node", "visibility"))));
  }

  private static PublishedPage mapPage(Record row) {
    return new PublishedPage(
        row.get(Columns.uuid("node_snapshot", "node_id")),
        row.get(Columns.text("node_snapshot", "title")),
        row.get(Columns.text("node_snapshot", "slug")),
        row.get(Columns.text("node_snapshot", "body")),
        row.get(Columns.integer("node_snapshot", "sort")),
        row.get(Columns.text("node", "visibility")),
        AuthorNames.choose(
            row.get(Columns.uuid("author_membership", "user_id")),
            row.get(Columns.text("author_user", "display_name"))));
  }
}
