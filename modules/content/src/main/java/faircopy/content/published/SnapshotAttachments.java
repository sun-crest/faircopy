package faircopy.content.published;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;

/** 只查询已发布快照。草稿正文里的附件引用不参与匿名或内部读者授权。 */
public final class SnapshotAttachments implements PublishedAttachments {

  private final DSLContext dsl;

  public SnapshotAttachments(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public boolean referencedInAnySnapshot(OrgId orgId, String reference) {
    if (reference == null || reference.isBlank()) {
      return false;
    }
    return dsl.fetchExists(
            dsl.selectOne()
                .from(Columns.table("node_snapshot"))
                .where(Columns.uuid("org_id").eq(orgId.value()))
                .and(containsIgnoreCase("body", reference)))
        || dsl.fetchExists(
            dsl.selectOne()
                .from(Columns.table("operation_snapshot"))
                .join(Columns.table("node_snapshot"))
                .on(operationSnapshotNodeMatches())
                .where(Columns.uuid("operation_snapshot", "org_id").eq(orgId.value()))
                .and(containsIgnoreCase("operation_snapshot.description", reference)));
  }

  @Override
  public boolean referencedInPublicSnapshot(OrgId orgId, UUID projectId, String reference) {
    if (reference == null || reference.isBlank()) {
      return false;
    }
    return dsl.fetchExists(
            dsl.selectOne()
                .from(Columns.table("node_snapshot"))
                .join(Columns.table("node"))
                .on(Columns.uuid("node", "id").eq(Columns.uuid("node_snapshot", "node_id")))
                .and(Columns.uuid("node", "org_id").eq(Columns.uuid("node_snapshot", "org_id")))
                .where(Columns.uuid("node_snapshot", "org_id").eq(orgId.value()))
                .and(Columns.uuid("node_snapshot", "project_id").eq(projectId))
                .and(Columns.text("node", "kind").eq("page"))
                .and(Columns.text("node", "visibility").eq("public"))
                .and(containsIgnoreCase("node_snapshot.body", reference)))
        || dsl.fetchExists(
            dsl.selectOne()
                .from(Columns.table("operation_snapshot"))
                .join(Columns.table("node_snapshot"))
                .on(operationSnapshotNodeMatches())
                .join(Columns.table("node"))
                .on(Columns.uuid("node", "id").eq(Columns.uuid("operation_snapshot", "node_id")))
                .and(
                    Columns.uuid("node", "org_id").eq(Columns.uuid("operation_snapshot", "org_id")))
                .where(Columns.uuid("operation_snapshot", "org_id").eq(orgId.value()))
                .and(Columns.uuid("operation_snapshot", "project_id").eq(projectId))
                .and(Columns.uuid("node_snapshot", "project_id").eq(projectId))
                .and(Columns.text("node", "kind").eq("api_group"))
                .and(Columns.text("node", "visibility").eq("public"))
                .and(containsIgnoreCase("operation_snapshot.description", reference)));
  }

  /** 操作快照只在所属分组仍有同一版本快照时才算已发布；地址比对与保存规则一样不区分大小写。 */
  private static Condition operationSnapshotNodeMatches() {
    return Columns.uuid("node_snapshot", "node_id")
        .eq(Columns.uuid("operation_snapshot", "node_id"))
        .and(
            Columns.uuid("node_snapshot", "org_id")
                .eq(Columns.uuid("operation_snapshot", "org_id")))
        .and(
            Columns.uuid("node_snapshot", "project_id")
                .eq(Columns.uuid("operation_snapshot", "project_id")))
        .and(
            Columns.uuid("node_snapshot", "version_id")
                .eq(Columns.uuid("operation_snapshot", "version_id")));
  }

  private static Condition containsIgnoreCase(String column, String reference) {
    return DSL.condition("strpos(lower(" + column + "), lower(?)) > 0", reference);
  }
}
