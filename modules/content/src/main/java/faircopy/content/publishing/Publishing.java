package faircopy.content.publishing;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.project.ProjectAccess;
import faircopy.project.Projects;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jooq.DSLContext;

/** 整版发布只撤下目标版本的快照，再按未删除草稿写入。不改可见性，不改 latest，不读写其他版本。下线只删该节点快照。 */
public final class Publishing {

  private final DSLContext dsl;
  private final ProjectAccess access;
  private final Projects projects;

  public Publishing(DSLContext dsl, ProjectAccess access, Projects projects) {
    this.dsl = dsl;
    this.access = access;
    this.projects = projects;
  }

  public void publish(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    access.requireWriter(orgId, projectId, actor);
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          var locked =
              tx.select(Columns.uuid("id"))
                  .from(Columns.table("product_version"))
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("project_id").eq(projectId))
                  .and(Columns.uuid("id").eq(versionId))
                  .forUpdate()
                  .fetchOne();
          if (locked == null) {
            throw DomainException.notFound();
          }
          OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
          tx.deleteFrom(Columns.table("operation_snapshot"))
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("project_id").eq(projectId))
              .and(Columns.uuid("version_id").eq(versionId))
              .execute();
          tx.deleteFrom(Columns.table("node_snapshot"))
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("project_id").eq(projectId))
              .and(Columns.uuid("version_id").eq(versionId))
              .execute();
          tx.execute(
              """
              insert into node_snapshot (
                node_id, org_id, project_id, version_id, title, slug, parent_id, sort,
                body, plain_text, published_at)
              select node_id, org_id, project_id, version_id, title, slug, parent_id, sort,
                body, plain_text, cast(? as timestamptz)
              from node_draft
              where org_id = ? and project_id = ? and version_id = ? and removed_at is null
              """,
              now,
              orgId.value(),
              projectId,
              versionId);
          tx.update(Columns.table("spec"))
              .set(Columns.text("published_document"), Columns.text("draft_document"))
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("project_id").eq(projectId))
              .and(Columns.uuid("version_id").eq(versionId))
              .execute();
          tx.execute(
              """
              insert into operation_snapshot (
                id, org_id, project_id, version_id, spec_id, node_id, method, path,
                operation_id, summary, description, tags, plain_text, published_at)
              select id, org_id, project_id, version_id, spec_id, node_id, method, path,
                operation_id, summary, description, tags, plain_text, cast(? as timestamptz)
              from operation_draft
              where org_id = ? and project_id = ? and version_id = ?
              """,
              now,
              orgId.value(),
              projectId,
              versionId);
          tx.update(Columns.table("product_version"))
              .set(Columns.time("published_at"), now)
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("project_id").eq(projectId))
              .and(Columns.uuid("id").eq(versionId))
              .execute();
        });
  }

  public void unpublish(OrgId orgId, UserId actor, UUID projectId, UUID versionId, UUID nodeId) {
    access.requireAdmin(orgId, projectId, actor);
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          if (!projects.versionExists(tx, orgId, projectId, versionId)) {
            throw DomainException.notFound();
          }
          boolean draft =
              tx.fetchExists(
                  tx.selectOne()
                      .from(Columns.table("node_draft"))
                      .where(Columns.uuid("org_id").eq(orgId.value()))
                      .and(Columns.uuid("project_id").eq(projectId))
                      .and(Columns.uuid("version_id").eq(versionId))
                      .and(Columns.uuid("node_id").eq(nodeId))
                      .and(Columns.time("removed_at").isNull()));
          if (!draft) {
            throw DomainException.notFound();
          }
          tx.deleteFrom(Columns.table("operation_snapshot"))
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("node_id").eq(nodeId))
              .execute();
          tx.deleteFrom(Columns.table("node_snapshot"))
              .where(Columns.uuid("org_id").eq(orgId.value()))
              .and(Columns.uuid("project_id").eq(projectId))
              .and(Columns.uuid("version_id").eq(versionId))
              .and(Columns.uuid("node_id").eq(nodeId))
              .execute();
        });
  }

  public void visibility(
      OrgId orgId, UserId actor, UUID projectId, UUID versionId, UUID nodeId, String visibility) {
    access.requireAdmin(orgId, projectId, actor);
    if (!"internal".equals(visibility) && !"public".equals(visibility)) {
      throw DomainException.invalid("可见性只能是内部或公开");
    }
    int updated =
        dsl.update(Columns.table("node"))
            .set(Columns.text("visibility"), visibility)
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("project_id").eq(projectId))
            .and(Columns.uuid("version_id").eq(versionId))
            .and(Columns.uuid("id").eq(nodeId))
            .and(Columns.text("kind").eq("page"))
            .execute();
    if (updated != 1) {
      throw DomainException.notFound();
    }
  }
}
