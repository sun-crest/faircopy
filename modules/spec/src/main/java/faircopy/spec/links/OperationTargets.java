package faircopy.spec.links;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** 从操作快照读取可用目标。只查已发布快照，不读草稿。 */
final class OperationTargets {

  private OperationTargets() {}

  static Map<String, Target> snapshots(
      DSLContext dsl, OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly) {
    var query =
        dsl.select(
                Columns.uuid("operation_snapshot", "spec_id"),
                Columns.text("operation_snapshot", "method"),
                Columns.text("operation_snapshot", "path"),
                Columns.uuid("node_snapshot", "node_id"),
                Columns.text("node_snapshot", "slug"))
            .from(Columns.table("operation_snapshot"))
            .join(Columns.table("node_snapshot"))
            .on(
                Columns.uuid("node_snapshot", "node_id")
                    .eq(Columns.uuid("operation_snapshot", "node_id")))
            .and(
                Columns.uuid("node_snapshot", "org_id")
                    .eq(Columns.uuid("operation_snapshot", "org_id")))
            .join(Columns.table("node"))
            .on(Columns.uuid("node", "id").eq(Columns.uuid("operation_snapshot", "node_id")))
            .and(Columns.uuid("node", "org_id").eq(Columns.uuid("operation_snapshot", "org_id")))
            .where(Columns.uuid("operation_snapshot", "org_id").eq(orgId.value()))
            .and(Columns.uuid("operation_snapshot", "project_id").eq(projectId))
            .and(Columns.uuid("operation_snapshot", "version_id").eq(versionId));
    if (publicOnly) {
      query = query.and(Columns.text("node", "visibility").eq("public"));
    }
    Map<String, Target> operations = new LinkedHashMap<>();
    query
        .fetch()
        .forEach(
            row -> {
              UUID specId = row.get(Columns.uuid("operation_snapshot", "spec_id"));
              String method = row.get(Columns.text("operation_snapshot", "method"));
              String path = row.get(Columns.text("operation_snapshot", "path"));
              operations.put(
                  OperationKeys.key(specId, method, path),
                  new Target(
                      method,
                      path,
                      row.get(Columns.uuid("node_snapshot", "node_id")),
                      row.get(Columns.text("node_snapshot", "slug"))));
            });
    return operations;
  }

  record Target(String method, String path, UUID groupNodeId, String groupSlug) {}
}
