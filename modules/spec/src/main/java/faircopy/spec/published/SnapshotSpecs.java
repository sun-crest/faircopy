package faircopy.spec.published;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import faircopy.spec.detail.OperationDetailsCodec;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;

/** 只读 operation_snapshot，按所属分组节点的公开可见性过滤。 */
public final class SnapshotSpecs implements PublishedSpecs {

  private final DSLContext dsl;

  public SnapshotSpecs(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public List<PublishedOperation> operations(
      OrgId orgId, UUID projectId, UUID versionId, UUID groupNodeId) {
    return dsl.select(
            Columns.text("operation_snapshot", "method"),
            Columns.text("operation_snapshot", "path"),
            Columns.text("operation_snapshot", "operation_id"),
            Columns.text("operation_snapshot", "summary"),
            Columns.text("operation_snapshot", "description"),
            Columns.array("operation_snapshot", "tags"),
            Columns.text("operation_snapshot", "detail_json"))
        .from(Columns.table("operation_snapshot"))
        .join(Columns.table("node"))
        .on(Columns.uuid("node", "id").eq(Columns.uuid("operation_snapshot", "node_id")))
        .and(Columns.uuid("node", "org_id").eq(Columns.uuid("operation_snapshot", "org_id")))
        .where(Columns.uuid("operation_snapshot", "org_id").eq(orgId.value()))
        .and(Columns.uuid("operation_snapshot", "project_id").eq(projectId))
        .and(Columns.uuid("operation_snapshot", "version_id").eq(versionId))
        .and(Columns.uuid("operation_snapshot", "node_id").eq(groupNodeId))
        .and(Columns.text("node", "kind").eq("api_group"))
        .and(Columns.text("node", "visibility").eq("public"))
        .orderBy(
            Columns.text("operation_snapshot", "path").asc(),
            Columns.text("operation_snapshot", "method").asc())
        .fetch(
            row ->
                new PublishedOperation(
                    row.get(Columns.text("operation_snapshot", "method")),
                    row.get(Columns.text("operation_snapshot", "path")),
                    row.get(Columns.text("operation_snapshot", "operation_id")),
                    row.get(Columns.text("operation_snapshot", "summary")),
                    row.get(Columns.text("operation_snapshot", "description")),
                    java.util.Arrays.asList(row.get(Columns.array("operation_snapshot", "tags"))),
                    OperationDetailsCodec.fromJson(
                        row.get(Columns.text("operation_snapshot", "detail_json")))));
  }
}
