package faircopy.content.workspace;

import faircopy.content.draft.DraftDocuments;
import faircopy.content.draft.DraftGroup;
import faircopy.content.draft.DraftPage;
import faircopy.content.published.PublishedDocuments;
import faircopy.content.published.PublishedGroup;
import faircopy.content.published.PublishedPage;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.project.ProjectAccess;
import faircopy.project.Projects;
import faircopy.project.VersionState;
import java.util.Optional;
import java.util.UUID;

/** 工作区阅读。内部读者只看快照；编辑者和项目管理员可以预览草稿。 */
public final class WorkspaceReading {

  private final ProjectAccess access;
  private final Projects projects;
  private final DraftDocuments drafts;
  private final PublishedDocuments published;

  public WorkspaceReading(
      ProjectAccess access,
      Projects projects,
      DraftDocuments drafts,
      PublishedDocuments published) {
    this.access = access;
    this.projects = projects;
    this.drafts = drafts;
    this.published = published;
  }

  public VersionPages openVersion(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    access.requireMember(orgId, actor);
    VersionState version =
        projects.findVersion(orgId, projectId, versionId).orElseThrow(DomainException::notFound);
    if (access.isWriter(orgId, projectId, actor)) {
      return new VersionPages(
          version.id(),
          version.label(),
          version.published(),
          version.latest(),
          "draft",
          drafts.list(orgId, actor, projectId, versionId).stream()
              .map(WorkspaceReading::fromDraft)
              .toList(),
          drafts.groups(orgId, actor, projectId, versionId).stream()
              .map(WorkspaceReading::fromDraftGroup)
              .toList());
    }
    if (!access.projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    return new VersionPages(
        version.id(),
        version.label(),
        version.published(),
        version.latest(),
        "published",
        published.list(orgId, projectId, versionId, false).stream()
            .map(WorkspaceReading::fromSnapshot)
            .toList(),
        published.groups(orgId, projectId, versionId, false).stream()
            .map(WorkspaceReading::fromSnapshotGroup)
            .toList());
  }

  public DraftPage openDraft(
      OrgId orgId, UserId actor, UUID projectId, UUID versionId, UUID nodeId) {
    return drafts.preview(orgId, actor, projectId, versionId, nodeId);
  }

  /** 工作区的已发布视图按节点读一页。组织成员可以读内部与公开快照，草稿已删除时搜索结果仍能打开。 */
  public Optional<PageItem> openPublished(
      OrgId orgId, UserId actor, UUID projectId, UUID versionId, UUID nodeId) {
    access.requireMember(orgId, actor);
    if (!access.projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    return published.find(orgId, projectId, versionId, nodeId).map(WorkspaceReading::fromSnapshot);
  }

  private static PageItem fromDraft(DraftPage page) {
    return new PageItem(
        page.nodeId(),
        page.title(),
        page.slug(),
        page.body(),
        page.visibility(),
        page.published(),
        page.authorName());
  }

  private static PageItem fromSnapshot(PublishedPage page) {
    return new PageItem(
        page.nodeId(),
        page.title(),
        page.slug(),
        page.body(),
        page.visibility(),
        true,
        page.authorName());
  }

  private static GroupItem fromDraftGroup(DraftGroup group) {
    return new GroupItem(
        group.nodeId(), group.title(), group.slug(), group.visibility(), group.published());
  }

  private static GroupItem fromSnapshotGroup(PublishedGroup group) {
    return new GroupItem(group.nodeId(), group.title(), group.slug(), group.visibility(), true);
  }
}
