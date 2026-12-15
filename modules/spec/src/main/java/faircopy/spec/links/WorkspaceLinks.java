package faircopy.spec.links;

import faircopy.content.draft.DraftDocuments;
import faircopy.content.draft.DraftPage;
import faircopy.content.published.PublishedDocuments;
import faircopy.content.published.PublishedPage;
import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.project.ProjectAccess;
import faircopy.project.Projects;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/** 工作区链接目标：编辑者和项目管理员解析同版本草稿树；普通成员只解析已发布快照（内部与公开）。 两种视图的页面都指向工作区页面，缺目标只表示不可用。 */
public final class WorkspaceLinks {

  private final DSLContext dsl;
  private final ProjectAccess access;
  private final Projects projects;
  private final DraftDocuments drafts;
  private final PublishedDocuments published;

  public WorkspaceLinks(
      DSLContext dsl,
      ProjectAccess access,
      Projects projects,
      DraftDocuments drafts,
      PublishedDocuments published) {
    this.dsl = dsl;
    this.access = access;
    this.projects = projects;
    this.drafts = drafts;
    this.published = published;
  }

  public LinkTargets workspace(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    access.requireMember(orgId, actor);
    projects.findVersion(orgId, projectId, versionId).orElseThrow(DomainException::notFound);
    boolean writer = access.isWriter(orgId, projectId, actor);
    if (!writer && !access.projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    Map<String, String> pages = new LinkedHashMap<>();
    if (writer) {
      for (DraftPage page : drafts.list(orgId, actor, projectId, versionId)) {
        pages.put(page.slug(), workspacePage(projectId, versionId, page.nodeId()));
      }
    } else {
      for (PublishedPage page : published.list(orgId, projectId, versionId, false)) {
        pages.put(page.slug(), workspacePage(projectId, versionId, page.nodeId()));
      }
    }
    Map<String, String> operations = new LinkedHashMap<>();
    if (writer) {
      draftOperations(orgId, projectId, versionId)
          .forEach(
              (key, operation) ->
                  operations.put(
                      key, workspaceGroup(projectId, versionId, operation.groupNodeId())));
    } else {
      OperationTargets.snapshots(dsl, orgId, projectId, versionId, false)
          .forEach(
              (key, operation) ->
                  operations.put(
                      key, workspaceGroup(projectId, versionId, operation.groupNodeId())));
    }
    return new LinkTargets(pages, operations);
  }

  private Map<String, OperationTargets.Target> draftOperations(
      OrgId orgId, UUID projectId, UUID versionId) {
    Map<String, OperationTargets.Target> operations = new LinkedHashMap<>();
    dsl.select(
            Columns.uuid("operation_draft", "spec_id"),
            Columns.text("operation_draft", "method"),
            Columns.text("operation_draft", "path"),
            Columns.uuid("node_draft", "node_id"),
            Columns.text("node_draft", "slug"))
        .from(Columns.table("operation_draft"))
        .join(Columns.table("node_draft"))
        .on(Columns.uuid("node_draft", "node_id").eq(Columns.uuid("operation_draft", "node_id")))
        .and(Columns.uuid("node_draft", "org_id").eq(Columns.uuid("operation_draft", "org_id")))
        .where(Columns.uuid("operation_draft", "org_id").eq(orgId.value()))
        .and(Columns.uuid("operation_draft", "project_id").eq(projectId))
        .and(Columns.uuid("operation_draft", "version_id").eq(versionId))
        .and(Columns.time("node_draft", "removed_at").isNull())
        .fetch()
        .forEach(
            row -> {
              UUID specId = row.get(Columns.uuid("operation_draft", "spec_id"));
              String method = row.get(Columns.text("operation_draft", "method"));
              String path = row.get(Columns.text("operation_draft", "path"));
              operations.put(
                  OperationKeys.key(specId, method, path),
                  new OperationTargets.Target(
                      method,
                      path,
                      row.get(Columns.uuid("node_draft", "node_id")),
                      row.get(Columns.text("node_draft", "slug"))));
            });
    return operations;
  }

  private static String workspacePage(UUID projectId, UUID versionId, UUID nodeId) {
    return "/projects/" + projectId + "/versions/" + versionId + "/pages/" + nodeId;
  }

  private static String workspaceGroup(UUID projectId, UUID versionId, UUID groupNodeId) {
    return "/projects/" + projectId + "/versions/" + versionId + "#group-" + groupNodeId;
  }
}
