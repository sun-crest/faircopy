package faircopy.content.draft;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.SqlExceptions;
import faircopy.identity.UserId;
import faircopy.org.AuthorNames;
import faircopy.project.ProjectAccess;
import faircopy.project.Projects;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jooq.DSLContext;
import org.jooq.Record;

/** 编辑只写草稿，不触碰已发布快照。新页面默认内部。API 分组草稿由导入维护，这里只读。 */
public final class PageDrafts implements DraftDocuments {

  private static final Pattern SLUG = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

  private final DSLContext dsl;
  private final ProjectAccess access;
  private final Projects projects;

  public PageDrafts(DSLContext dsl, ProjectAccess access, Projects projects) {
    this.dsl = dsl;
    this.access = access;
    this.projects = projects;
  }

  @Override
  public DraftPage create(
      OrgId orgId,
      UserId actor,
      UUID projectId,
      UUID versionId,
      String title,
      String slug,
      String body) {
    access.requireWriter(orgId, projectId, actor);
    String keptTitle = title(title);
    String keptSlug = slug(slug);
    String keptBody = body(body);
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          if (!projects.versionExists(tx, orgId, projectId, versionId)) {
            throw DomainException.notFound();
          }
          AttachmentReferences.requireInOrg(tx, orgId, keptBody, "正文引用了不属于本组织的附件");
          Integer max =
              tx.select(org.jooq.impl.DSL.max(Columns.integer("sort")))
                  .from(Columns.table("node_draft"))
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("project_id").eq(projectId))
                  .and(Columns.uuid("version_id").eq(versionId))
                  .fetchOne(0, Integer.class);
          int sort = max == null ? 1 : max + 1;
          UUID nodeId = UUID.randomUUID();
          tx.insertInto(Columns.table("node"))
              .columns(
                  Columns.uuid("id"),
                  Columns.uuid("org_id"),
                  Columns.uuid("project_id"),
                  Columns.uuid("version_id"),
                  Columns.text("kind"),
                  Columns.text("visibility"),
                  Columns.uuid("created_by"))
              .values(
                  nodeId, orgId.value(), projectId, versionId, "page", "internal", actor.value())
              .execute();
          try {
            tx.insertInto(Columns.table("node_draft"))
                .columns(
                    Columns.uuid("node_id"),
                    Columns.uuid("org_id"),
                    Columns.uuid("project_id"),
                    Columns.uuid("version_id"),
                    Columns.text("title"),
                    Columns.text("slug"),
                    Columns.integer("sort"),
                    Columns.text("body"),
                    Columns.text("plain_text"))
                .values(
                    nodeId,
                    orgId.value(),
                    projectId,
                    versionId,
                    keptTitle,
                    keptSlug,
                    sort,
                    keptBody,
                    MarkdownPlainText.extract(keptBody))
                .execute();
          } catch (RuntimeException error) {
            throw SqlExceptions.uniqueOrRethrow(error, "这个路径已经有页面使用");
          }
          return new DraftPage(
              nodeId,
              keptTitle,
              keptSlug,
              keptBody,
              sort,
              "internal",
              false,
              AuthorNames.ofMember(tx, orgId, actor.value()));
        });
  }

  @Override
  public DraftPage update(
      OrgId orgId,
      UserId actor,
      UUID projectId,
      UUID versionId,
      UUID nodeId,
      String title,
      String slug,
      String body) {
    access.requireWriter(orgId, projectId, actor);
    String keptTitle = title(title);
    String keptSlug = slug(slug);
    String keptBody = body(body);
    dsl.transaction(
        configuration -> {
          DSLContext tx = configuration.dsl();
          boolean page =
              tx.fetchExists(
                  tx.selectOne()
                      .from(Columns.table("node"))
                      .where(Columns.uuid("org_id").eq(orgId.value()))
                      .and(Columns.uuid("project_id").eq(projectId))
                      .and(Columns.uuid("version_id").eq(versionId))
                      .and(Columns.uuid("id").eq(nodeId))
                      .and(Columns.text("kind").eq("page")));
          if (!page) {
            // 分组草稿的标题、路径、正文由导入维护，页面更新接口不能改写。
            throw DomainException.notFound();
          }
          AttachmentReferences.requireInOrg(tx, orgId, keptBody, "正文引用了不属于本组织的附件");
          int updated;
          try {
            updated =
                tx.update(Columns.table("node_draft"))
                    .set(Columns.text("title"), keptTitle)
                    .set(Columns.text("slug"), keptSlug)
                    .set(Columns.text("body"), keptBody)
                    .set(Columns.text("plain_text"), MarkdownPlainText.extract(keptBody))
                    .where(Columns.uuid("org_id").eq(orgId.value()))
                    .and(Columns.uuid("project_id").eq(projectId))
                    .and(Columns.uuid("version_id").eq(versionId))
                    .and(Columns.uuid("node_id").eq(nodeId))
                    .and(Columns.time("removed_at").isNull())
                    .execute();
          } catch (RuntimeException error) {
            throw SqlExceptions.uniqueOrRethrow(error, "这个路径已经有页面使用");
          }
          if (updated != 1) {
            throw DomainException.notFound();
          }
        });
    return preview(orgId, actor, projectId, versionId, nodeId);
  }

  @Override
  public DraftPage preview(OrgId orgId, UserId actor, UUID projectId, UUID versionId, UUID nodeId) {
    if (!access.projectExists(orgId, projectId) || !access.isWriter(orgId, projectId, actor)) {
      throw DomainException.notFound();
    }
    List<DraftPage> rows = rows(orgId, projectId, versionId, nodeId);
    if (rows.isEmpty()) {
      throw DomainException.notFound();
    }
    return rows.get(0);
  }

  @Override
  public List<DraftPage> list(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    if (!access.projectExists(orgId, projectId) || !access.isWriter(orgId, projectId, actor)) {
      throw DomainException.notFound();
    }
    return rows(orgId, projectId, versionId, null);
  }

  private List<DraftPage> rows(OrgId orgId, UUID projectId, UUID versionId, UUID nodeId) {
    var query =
        dsl.select(
                Columns.uuid("node_draft", "node_id"),
                Columns.text("node_draft", "title"),
                Columns.text("node_draft", "slug"),
                Columns.text("node_draft", "body"),
                Columns.integer("node_draft", "sort"),
                Columns.text("node", "visibility"),
                Columns.uuid("node_snapshot", "node_id"),
                Columns.uuid("author_membership", "user_id"),
                Columns.text("author_user", "display_name"))
            .from(Columns.table("node_draft"))
            .join(Columns.table("node"))
            .on(Columns.uuid("node", "id").eq(Columns.uuid("node_draft", "node_id")))
            .and(Columns.uuid("node", "org_id").eq(Columns.uuid("node_draft", "org_id")))
            .leftJoin(Columns.table("node_snapshot"))
            .on(Columns.uuid("node_snapshot", "node_id").eq(Columns.uuid("node_draft", "node_id")))
            .and(Columns.uuid("node_snapshot", "org_id").eq(Columns.uuid("node_draft", "org_id")))
            .leftJoin(Columns.table("org_membership").as("author_membership"))
            .on(Columns.uuid("author_membership", "org_id").eq(Columns.uuid("node", "org_id")))
            .and(
                Columns.uuid("author_membership", "user_id").eq(Columns.uuid("node", "created_by")))
            .leftJoin(Columns.table("app_user").as("author_user"))
            .on(Columns.uuid("author_user", "id").eq(Columns.uuid("node", "created_by")))
            .where(Columns.uuid("node_draft", "org_id").eq(orgId.value()))
            .and(Columns.uuid("node_draft", "project_id").eq(projectId))
            .and(Columns.uuid("node_draft", "version_id").eq(versionId))
            .and(Columns.time("node_draft", "removed_at").isNull())
            .and(Columns.text("node", "kind").eq("page"));
    if (nodeId != null) {
      query = query.and(Columns.uuid("node_draft", "node_id").eq(nodeId));
    }
    return query.orderBy(Columns.integer("node_draft", "sort").asc()).fetch(PageDrafts::map);
  }

  @Override
  public List<DraftGroup> groups(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    if (!access.projectExists(orgId, projectId) || !access.isWriter(orgId, projectId, actor)) {
      throw DomainException.notFound();
    }
    return dsl.select(
            Columns.uuid("node_draft", "node_id"),
            Columns.text("node_draft", "title"),
            Columns.text("node_draft", "slug"),
            Columns.text("node", "visibility"),
            Columns.uuid("node_snapshot", "node_id"))
        .from(Columns.table("node_draft"))
        .join(Columns.table("node"))
        .on(Columns.uuid("node", "id").eq(Columns.uuid("node_draft", "node_id")))
        .and(Columns.uuid("node", "org_id").eq(Columns.uuid("node_draft", "org_id")))
        .leftJoin(Columns.table("node_snapshot"))
        .on(Columns.uuid("node_snapshot", "node_id").eq(Columns.uuid("node_draft", "node_id")))
        .and(Columns.uuid("node_snapshot", "org_id").eq(Columns.uuid("node_draft", "org_id")))
        .where(Columns.uuid("node_draft", "org_id").eq(orgId.value()))
        .and(Columns.uuid("node_draft", "project_id").eq(projectId))
        .and(Columns.uuid("node_draft", "version_id").eq(versionId))
        .and(Columns.time("node_draft", "removed_at").isNull())
        .and(Columns.text("node", "kind").eq("api_group"))
        .orderBy(Columns.integer("node_draft", "sort").asc())
        .fetch(
            row ->
                new DraftGroup(
                    row.get(Columns.uuid("node_draft", "node_id")),
                    row.get(Columns.text("node_draft", "title")),
                    row.get(Columns.text("node_draft", "slug")),
                    row.get(Columns.text("node", "visibility")),
                    row.get(Columns.uuid("node_snapshot", "node_id")) != null));
  }

  private static DraftPage map(Record row) {
    return new DraftPage(
        row.get(Columns.uuid("node_draft", "node_id")),
        row.get(Columns.text("node_draft", "title")),
        row.get(Columns.text("node_draft", "slug")),
        row.get(Columns.text("node_draft", "body")),
        row.get(Columns.integer("node_draft", "sort")),
        row.get(Columns.text("node", "visibility")),
        row.get(Columns.uuid("node_snapshot", "node_id")) != null,
        AuthorNames.choose(
            row.get(Columns.uuid("author_membership", "user_id")),
            row.get(Columns.text("author_user", "display_name"))));
  }

  private static String title(String raw) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid("请填写标题");
    }
    String trimmed = raw.trim();
    if (trimmed.length() > 200) {
      throw DomainException.invalid("标题太长");
    }
    return trimmed;
  }

  private static String slug(String raw) {
    if (raw == null || raw.isBlank()) {
      throw DomainException.invalid("请填写路径");
    }
    String trimmed = raw.trim().toLowerCase(java.util.Locale.ROOT);
    if (trimmed.length() > 80 || !SLUG.matcher(trimmed).matches()) {
      throw DomainException.invalid("路径只能使用小写字母、数字和连字符");
    }
    return trimmed;
  }

  private static String body(String raw) {
    String value = raw == null ? "" : raw;
    if (value.length() > 200_000) {
      throw DomainException.invalid("正文太长");
    }
    return value;
  }
}
