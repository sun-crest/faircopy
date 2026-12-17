package faircopy.spec.importapp;

import faircopy.content.draft.AttachmentReferences;
import faircopy.content.draft.MarkdownPlainText;
import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.SqlExceptions;
import faircopy.identity.UserId;
import faircopy.project.ProjectAccess;
import faircopy.project.Projects;
import faircopy.spec.detail.OperationDetailsCodec;
import faircopy.spec.importport.OpenApiParser;
import faircopy.spec.importport.OpenApiRejectedException;
import faircopy.spec.importport.ParsedOperation;
import faircopy.spec.importport.ParsedSpec;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * 按规格 id 导入。首次创建 spec 记录，再导入必须带该 id、只替换本规格在本版本的草稿。 解析失败或写入中途失败都整次回滚；已发布快照、已发布副本和其他版本不读写。
 * 分组按项目的导航结构策略生成：tag 仍在的分组保留节点 id、可见性和编辑者改过的父节点与排序， 新 tag 新建默认内部的节点，消失的 tag 只在草稿上标记删除。
 */
public final class SpecImports {

  private final DSLContext dsl;
  private final ProjectAccess access;
  private final Projects projects;

  public SpecImports(DSLContext dsl, ProjectAccess access, Projects projects) {
    this.dsl = dsl;
    this.access = access;
    this.projects = projects;
  }

  /** 只解析并返回结果，不写库。编辑者与项目管理员可用。 */
  public ParsedSpec preview(
      OrgId orgId, UserId actor, UUID projectId, UUID versionId, String document) {
    access.requireWriter(orgId, projectId, actor);
    if (!projects.versionExists(dsl, orgId, projectId, versionId)) {
      throw DomainException.notFound();
    }
    return OpenApiParser.parse(requireDocument(document));
  }

  /** 首次导入（specId 为 null）创建记录；再导入只替换草稿文档并重写本规格的草稿分组与操作。 */
  public ImportedSpec importDocument(
      OrgId orgId, UserId actor, UUID projectId, UUID versionId, String document, UUID specId) {
    access.requireWriter(orgId, projectId, actor);
    String keptDocument = requireDocument(document);
    ParsedSpec parsed = OpenApiParser.parse(keptDocument);
    OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
    return dsl.transactionResult(
        configuration -> {
          DSLContext tx = configuration.dsl();
          if (!projects.versionExists(tx, orgId, projectId, versionId)) {
            throw DomainException.notFound();
          }
          String navPolicy =
              tx.select(Columns.text("nav_policy"))
                  .from(Columns.table("project"))
                  .where(Columns.uuid("org_id").eq(orgId.value()))
                  .and(Columns.uuid("id").eq(projectId))
                  .fetchOne(Columns.text("nav_policy"));
          UUID keptId = specId == null ? UUID.randomUUID() : specId;
          if (specId == null) {
            tx.insertInto(Columns.table("spec"))
                .columns(
                    Columns.uuid("id"),
                    Columns.uuid("org_id"),
                    Columns.uuid("project_id"),
                    Columns.uuid("version_id"),
                    Columns.text("label"),
                    Columns.text("draft_document"))
                .values(keptId, orgId.value(), projectId, versionId, parsed.label(), keptDocument)
                .execute();
          } else {
            int updated =
                tx.update(Columns.table("spec"))
                    .set(Columns.text("label"), parsed.label())
                    .set(Columns.text("draft_document"), keptDocument)
                    .set(Columns.time("updated_at"), now)
                    .where(Columns.uuid("org_id").eq(orgId.value()))
                    .and(Columns.uuid("id").eq(specId))
                    .and(Columns.uuid("project_id").eq(projectId))
                    .and(Columns.uuid("version_id").eq(versionId))
                    .execute();
            if (updated != 1) {
              throw DomainException.notFound();
            }
          }
          Map<String, UUID> groups =
              syncGroups(tx, orgId, actor, projectId, versionId, keptId, navPolicy, parsed);
          rewriteOperations(tx, orgId, projectId, versionId, keptId, groups, navPolicy, parsed);
          return new ImportedSpec(
              keptId, parsed.label(), parsed.operations().size(), groupViews(tx, orgId, keptId));
        });
  }

  /** 工作区里列出该版本的规格，供再导入选择。 */
  public List<SpecSummary> list(OrgId orgId, UserId actor, UUID projectId, UUID versionId) {
    access.requireWriter(orgId, projectId, actor);
    if (!projects.versionExists(dsl, orgId, projectId, versionId)) {
      throw DomainException.notFound();
    }
    var count = org.jooq.impl.DSL.count(Columns.uuid("operation_draft", "id"));
    return dsl.select(
            Columns.uuid("spec", "id"),
            Columns.text("spec", "label"),
            count,
            Columns.time("spec", "updated_at"))
        .from(Columns.table("spec"))
        .leftJoin(Columns.table("operation_draft"))
        .on(Columns.uuid("operation_draft", "spec_id").eq(Columns.uuid("spec", "id")))
        .and(Columns.uuid("operation_draft", "org_id").eq(Columns.uuid("spec", "org_id")))
        .where(Columns.uuid("spec", "org_id").eq(orgId.value()))
        .and(Columns.uuid("spec", "project_id").eq(projectId))
        .and(Columns.uuid("spec", "version_id").eq(versionId))
        .groupBy(
            Columns.uuid("spec", "id"),
            Columns.text("spec", "label"),
            Columns.time("spec", "updated_at"))
        .orderBy(Columns.time("spec", "created_at").asc())
        .fetch(
            row ->
                new SpecSummary(
                    row.get(Columns.uuid("spec", "id")),
                    row.get(Columns.text("spec", "label")),
                    row.get(count, Integer.class),
                    row.get(Columns.time("spec", "updated_at"))));
  }

  private static final int MAX_DOCUMENT_CHARS = 1_000_000;

  private static String requireDocument(String document) {
    if (document == null || document.isBlank()) {
      throw DomainException.invalid("请粘贴 OpenAPI 文档");
    }
    if (document.length() > MAX_DOCUMENT_CHARS) {
      throw DomainException.invalid("OpenAPI 文档太长");
    }
    return document;
  }

  /** 分组只按操作的主 tag（第一个非空 tag）生成；空串表示未分组。 */
  private static String primaryTag(ParsedOperation operation) {
    for (String tag : operation.tags()) {
      if (tag != null && !tag.isBlank()) {
        return tag;
      }
    }
    return "";
  }

  /** 期望的分组 key 的有序列表。key 为空串表示未分组（by_tag 下无 tag 的操作）。 */
  private static List<String> wantedKeys(String navPolicy, ParsedSpec parsed) {
    if ("whole_spec".equals(navPolicy)) {
      return List.of("");
    }
    List<String> keys = new ArrayList<>();
    for (ParsedOperation operation : parsed.operations()) {
      String key = primaryTag(operation);
      if (!keys.contains(key)) {
        keys.add(key);
      }
    }
    return keys;
  }

  private static String tagKey(String apiTag) {
    return apiTag == null ? "" : apiTag;
  }

  private Map<String, UUID> syncGroups(
      DSLContext tx,
      OrgId orgId,
      UserId actor,
      UUID projectId,
      UUID versionId,
      UUID specId,
      String navPolicy,
      ParsedSpec parsed) {
    Map<String, UUID> existing = new HashMap<>();
    tx.select(Columns.uuid("node", "id"), Columns.text("node", "api_tag"))
        .from(Columns.table("node"))
        .join(Columns.table("node_draft"))
        .on(Columns.uuid("node_draft", "node_id").eq(Columns.uuid("node", "id")))
        .and(Columns.uuid("node_draft", "org_id").eq(Columns.uuid("node", "org_id")))
        .where(Columns.uuid("node", "org_id").eq(orgId.value()))
        .and(Columns.uuid("node", "spec_id").eq(specId))
        .and(Columns.text("node", "kind").eq("api_group"))
        .fetch()
        .forEach(
            row -> {
              UUID nodeId = row.get(Columns.uuid("node", "id"));
              String tag = row.get(Columns.text("node", "api_tag"));
              if (tag != null && !tag.isEmpty()) {
                existing.put(tag, nodeId);
              } else {
                existing.putIfAbsent("", nodeId);
              }
            });

    List<String> wanted = wantedKeys(navPolicy, parsed);
    for (Map.Entry<String, UUID> entry : existing.entrySet()) {
      if (!wanted.contains(entry.getKey())) {
        tx.update(Columns.table("node_draft"))
            .set(Columns.time("removed_at"), OffsetDateTime.now(ZoneOffset.UTC))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("node_id").eq(entry.getValue()))
            .execute();
      }
    }

    Map<String, UUID> groups = new LinkedHashMap<>();
    Integer maxSort = maxSort(tx, orgId, projectId, versionId);
    for (String key : wanted) {
      UUID nodeId = existing.get(key);
      if (nodeId != null) {
        String currentSlug =
            tx.select(Columns.text("node_draft", "slug"))
                .from(Columns.table("node_draft"))
                .where(Columns.uuid("org_id").eq(orgId.value()))
                .and(Columns.uuid("node_id").eq(nodeId))
                .fetchOne(Columns.text("node_draft", "slug"));
        String keptSlug =
            takenSlug(tx, orgId, projectId, versionId, currentSlug, nodeId)
                ? availableSlug(
                    tx, orgId, projectId, versionId, slugOf(navPolicy, key, parsed.label()), nodeId)
                : currentSlug;
        tx.update(Columns.table("node_draft"))
            .set(Columns.time("removed_at"), (OffsetDateTime) null)
            .set(Columns.text("title"), titleOf(navPolicy, key, parsed.label()))
            .set(Columns.text("slug"), keptSlug)
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("node_id").eq(nodeId))
            .execute();
        // api_tag 与当前导航策略对齐（whole_spec 为 null，by_tag 的空 key 为空串）。
        // 只改这一列，不碰可见性和父节点。唯一索引保证同一 spec 每个 api_tag 至多一行，
        // 更新值只会落到自己头上，不会撞 node_api_tag_idx / node_whole_spec_group_idx。
        String canonicalApiTag =
            "whole_spec".equals(navPolicy) || key.isEmpty()
                ? ("whole_spec".equals(navPolicy) ? null : "")
                : key;
        tx.update(Columns.table("node"))
            .set(Columns.text("api_tag"), canonicalApiTag)
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("id").eq(nodeId))
            .and(Columns.text("kind").eq("api_group"))
            .execute();
      } else {
        int sort = maxSort == null ? 1 : maxSort + 1;
        maxSort = sort;
        nodeId =
            createGroupNode(
                tx,
                orgId,
                actor,
                projectId,
                versionId,
                specId,
                navPolicy,
                key,
                parsed.label(),
                sort);
      }
      groups.put(key, nodeId);
    }
    return groups;
  }

  private Integer maxSort(DSLContext tx, OrgId orgId, UUID projectId, UUID versionId) {
    return tx.select(org.jooq.impl.DSL.max(Columns.integer("sort")))
        .from(Columns.table("node_draft"))
        .where(Columns.uuid("org_id").eq(orgId.value()))
        .and(Columns.uuid("project_id").eq(projectId))
        .and(Columns.uuid("version_id").eq(versionId))
        .fetchOne(org.jooq.impl.DSL.max(Columns.integer("sort")));
  }

  private UUID createGroupNode(
      DSLContext tx,
      OrgId orgId,
      UserId actor,
      UUID projectId,
      UUID versionId,
      UUID specId,
      String navPolicy,
      String key,
      String label,
      int sort) {
    UUID nodeId = UUID.randomUUID();
    tx.insertInto(Columns.table("node"))
        .columns(
            Columns.uuid("id"),
            Columns.uuid("org_id"),
            Columns.uuid("project_id"),
            Columns.uuid("version_id"),
            Columns.text("kind"),
            Columns.text("visibility"),
            Columns.uuid("spec_id"),
            Columns.text("api_tag"),
            Columns.uuid("created_by"))
        .values(
            nodeId,
            orgId.value(),
            projectId,
            versionId,
            "api_group",
            "internal",
            specId,
            "whole_spec".equals(navPolicy) ? null : key,
            actor.value())
        .execute();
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
            titleOf(navPolicy, key, label),
            availableSlug(tx, orgId, projectId, versionId, slugOf(navPolicy, key, label), null),
            sort,
            "",
            "")
        .execute();
    return nodeId;
  }

  private static String titleOf(String navPolicy, String key, String label) {
    if ("whole_spec".equals(navPolicy)) {
      return label.isBlank() ? "API" : label;
    }
    return key.isEmpty() ? "未分组" : key;
  }

  /**
   * 分组 slug 用 tag 派生。中文等无法 slug 化的 tag 落到固定后备值；占用冲突由 availableSlug 加后缀。标题同样随 tag 或规格名更新，不保留手工改名。
   */
  private static String slugOf(String navPolicy, String key, String label) {
    if ("whole_spec".equals(navPolicy)) {
      return orFallback(slugify(label), "api");
    }
    if (key.isBlank()) {
      return "untagged";
    }
    return orFallback(slugify(key), "group");
  }

  private static String orFallback(String slug, String fallback) {
    return slug.isEmpty() ? fallback : slug;
  }

  private static String slugify(String raw) {
    String slug =
        raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
    if (slug.length() > 60) {
      slug = slug.substring(0, 60).replaceAll("-+$", "");
    }
    return slug;
  }

  private static String availableSlug(
      DSLContext tx, OrgId orgId, UUID projectId, UUID versionId, String base, UUID exceptNodeId) {
    String slug = base;
    int attempt = 2;
    while (takenSlug(tx, orgId, projectId, versionId, slug, exceptNodeId)) {
      slug = base + "-" + attempt;
      attempt++;
    }
    return slug;
  }

  private static boolean takenSlug(
      DSLContext tx, OrgId orgId, UUID projectId, UUID versionId, String slug, UUID exceptNodeId) {
    var query =
        tx.selectOne()
            .from(Columns.table("node_draft"))
            .where(Columns.uuid("org_id").eq(orgId.value()))
            .and(Columns.uuid("project_id").eq(projectId))
            .and(Columns.uuid("version_id").eq(versionId))
            .and(Columns.text("slug").eq(slug))
            .and(Columns.time("removed_at").isNull());
    if (exceptNodeId != null) {
      query = query.and(Columns.uuid("node_id").ne(exceptNodeId));
    }
    return tx.fetchExists(query);
  }

  private void rewriteOperations(
      DSLContext tx,
      OrgId orgId,
      UUID projectId,
      UUID versionId,
      UUID specId,
      Map<String, UUID> groups,
      String navPolicy,
      ParsedSpec parsed) {
    tx.deleteFrom(Columns.table("operation_draft"))
        .where(Columns.uuid("org_id").eq(orgId.value()))
        .and(Columns.uuid("spec_id").eq(specId))
        .execute();
    for (ParsedOperation operation : parsed.operations()) {
      UUID nodeId = groups.get(groupKeyFor(operation, groups));
      if (nodeId == null) {
        throw new OpenApiRejectedException(
            List.of("操作没有落到分组: " + operation.method() + " " + operation.path()));
      }
      AttachmentReferences.requireInOrg(
          tx,
          orgId,
          operation.description(),
          "操作 " + operation.method() + " " + operation.path() + " 的描述引用了不属于本组织的附件");
      try {
        tx.insertInto(Columns.table("operation_draft"))
            .columns(
                Columns.uuid("id"),
                Columns.uuid("org_id"),
                Columns.uuid("project_id"),
                Columns.uuid("version_id"),
                Columns.uuid("spec_id"),
                Columns.uuid("node_id"),
                Columns.text("method"),
                Columns.text("path"),
                Columns.text("operation_id"),
                Columns.text("summary"),
                Columns.text("description"),
                Columns.array("tags"),
                Columns.text("plain_text"),
                Columns.text("detail_json"))
            .values(
                UUID.randomUUID(),
                orgId.value(),
                projectId,
                versionId,
                specId,
                nodeId,
                operation.method(),
                operation.path(),
                operation.operationId(),
                operation.summary(),
                operation.description(),
                operation.tags().isEmpty()
                    ? new String[0]
                    : operation.tags().stream().toArray(String[]::new),
                operationPlainText(operation),
                OperationDetailsCodec.toJson(operation.details()))
            .execute();
      } catch (RuntimeException error) {
        if (SqlExceptions.isUnique(error)) {
          throw new OpenApiRejectedException(
              List.of("同一份规格里 method 加 path 必须唯一: " + operation.method() + " " + operation.path()));
        }
        throw error;
      }
    }
  }

  private static String groupKeyFor(ParsedOperation operation, Map<String, UUID> groups) {
    String key = primaryTag(operation);
    return groups.containsKey(key) ? key : "";
  }

  private static String operationPlainText(ParsedOperation operation) {
    StringBuilder text = new StringBuilder(operation.method()).append(' ').append(operation.path());
    if (operation.operationId() != null) {
      text.append(' ').append(operation.operationId());
    }
    if (operation.summary() != null) {
      text.append(' ').append(operation.summary());
    }
    if (operation.description() != null) {
      text.append(' ').append(MarkdownPlainText.extract(operation.description()));
    }
    if (!operation.tags().isEmpty()) {
      text.append(' ').append(String.join(" ", operation.tags()));
    }
    return text.toString();
  }

  private static List<SpecGroup> groupViews(DSLContext tx, OrgId orgId, UUID specId) {
    return tx.select(
            Columns.uuid("node", "id"),
            Columns.text("node", "api_tag"),
            Columns.text("node_draft", "title"),
            Columns.text("node_draft", "slug"))
        .from(Columns.table("node"))
        .join(Columns.table("node_draft"))
        .on(Columns.uuid("node_draft", "node_id").eq(Columns.uuid("node", "id")))
        .and(Columns.uuid("node_draft", "org_id").eq(Columns.uuid("node", "org_id")))
        .where(Columns.uuid("node", "org_id").eq(orgId.value()))
        .and(Columns.uuid("node", "spec_id").eq(specId))
        .and(Columns.text("node", "kind").eq("api_group"))
        .and(Columns.time("node_draft", "removed_at").isNull())
        .orderBy(Columns.integer("node_draft", "sort").asc())
        .fetch(
            row ->
                new SpecGroup(
                    row.get(Columns.uuid("node", "id")),
                    nullApiTag(row.get(Columns.text("node", "api_tag"))),
                    row.get(Columns.text("node_draft", "title")),
                    row.get(Columns.text("node_draft", "slug"))));
  }

  private static String nullApiTag(String apiTag) {
    return apiTag == null ? null : tagKey(apiTag);
  }
}
