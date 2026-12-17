package faircopy.search.draft;

import faircopy.identity.Columns;
import faircopy.identity.DomainException;
import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import faircopy.project.ProjectAccess;
import faircopy.search.OperationHit;
import faircopy.search.PageHit;
import faircopy.search.SearchInput;
import faircopy.search.SearchResults;
import faircopy.search.Snippets;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;

/**
 * 工作区搜索。页面按节点合并：未删除草稿优先，草稿已删除但仍有快照时用快照。 操作按 spec_id + method + path 合并，未删除分组下的草稿操作优先。
 * 查询始终带组织、项目条件，跨版本但不跨项目。
 */
public final class DraftSearchQuery implements DraftSearch {

  private final DSLContext dsl;
  private final ProjectAccess access;

  public DraftSearchQuery(DSLContext dsl, ProjectAccess access) {
    this.dsl = dsl;
    this.access = access;
  }

  @Override
  public SearchResults search(OrgId orgId, UserId actor, UUID projectId, String query) {
    access.requireMember(orgId, actor);
    if (!access.projectExists(orgId, projectId)) {
      throw DomainException.notFound();
    }
    String term = SearchInput.normalize(query);
    if (term.isEmpty()) {
      return SearchResults.empty();
    }
    if (access.isWriter(orgId, projectId, actor)) {
      return SearchResults.of(
          writerPages(orgId, projectId, term), writerOperations(orgId, projectId, term));
    }
    return SearchResults.of(
        readerPages(orgId, projectId, term), readerOperations(orgId, projectId, term));
  }

  private List<PageHit> writerPages(OrgId orgId, UUID projectId, String term) {
    String sql =
        """
        with candidates as (
          select nd.node_id, nd.org_id, nd.project_id, nd.version_id,
                 nd.title, nd.slug, nd.plain_text, nd.search_vector, true as draft_row
          from node_draft nd
          join node n on n.id = nd.node_id and n.org_id = nd.org_id
          where nd.org_id = ? and nd.project_id = ? and nd.removed_at is null
            and n.kind = 'page'
          union all
          select ns.node_id, ns.org_id, ns.project_id, ns.version_id,
                 ns.title, ns.slug, ns.plain_text, ns.search_vector, false as draft_row
          from node_snapshot ns
          join node n on n.id = ns.node_id and n.org_id = ns.org_id
          where ns.org_id = ? and ns.project_id = ? and n.kind = 'page'
            and not exists (
              select 1 from node_draft active
              where active.org_id = ns.org_id and active.node_id = ns.node_id
                and active.removed_at is null
            )
        ),
        q as (select websearch_to_tsquery('simple', faircopy_search_text(?)) as query)
        select c.node_id, c.title, c.slug, c.version_id, pv.label as version_label,
               c.draft_row, c.plain_text
        from candidates c
        join product_version pv
          on pv.org_id = c.org_id and pv.project_id = c.project_id and pv.id = c.version_id
        cross join q
        where c.search_vector @@ q.query
        order by ts_rank_cd(c.search_vector, q.query) desc,
                 c.title asc, pv.label asc, c.node_id asc
        limit ?
        """;
    return dsl.resultQuery(
            sql, orgId.value(), projectId, orgId.value(), projectId, term, SearchInput.LIMIT + 1)
        .fetch(row -> pageHit(row, projectId, term));
  }

  private List<PageHit> readerPages(OrgId orgId, UUID projectId, String term) {
    String sql =
        """
        with q as (select websearch_to_tsquery('simple', faircopy_search_text(?)) as query)
        select ns.node_id, ns.title, ns.slug, ns.version_id, pv.label as version_label,
               false as draft_row, ns.plain_text
        from node_snapshot ns
        join node n on n.id = ns.node_id and n.org_id = ns.org_id
        join product_version pv
          on pv.org_id = ns.org_id and pv.project_id = ns.project_id and pv.id = ns.version_id
        cross join q
        where ns.org_id = ? and ns.project_id = ? and n.kind = 'page'
          and n.visibility in ('internal', 'public')
          and ns.search_vector @@ q.query
        order by ts_rank_cd(ns.search_vector, q.query) desc,
                 ns.title asc, pv.label asc, ns.node_id asc
        limit ?
        """;
    return dsl.resultQuery(sql, term, orgId.value(), projectId, SearchInput.LIMIT + 1)
        .fetch(row -> pageHit(row, projectId, term));
  }

  private List<OperationHit> writerOperations(OrgId orgId, UUID projectId, String term) {
    String sql =
        """
        with candidates as (
          select od.spec_id, od.method, od.path, od.operation_id, od.summary, od.plain_text,
                 od.search_vector, od.org_id, od.project_id, od.version_id,
                 nd.node_id as group_node_id, nd.title as group_title, nd.slug as group_slug,
                 true as draft_row
          from operation_draft od
          join node_draft nd
            on nd.node_id = od.node_id and nd.org_id = od.org_id
           and nd.version_id = od.version_id
          join node n on n.id = od.node_id and n.org_id = od.org_id
          where od.org_id = ? and od.project_id = ? and nd.removed_at is null
            and n.kind = 'api_group'
          union all
          select os.spec_id, os.method, os.path, os.operation_id, os.summary, os.plain_text,
                 os.search_vector, os.org_id, os.project_id, os.version_id,
                 ns.node_id, ns.title, ns.slug, false as draft_row
          from operation_snapshot os
          join node_snapshot ns
            on ns.node_id = os.node_id and ns.org_id = os.org_id
           and ns.version_id = os.version_id
          join node n on n.id = os.node_id and n.org_id = os.org_id
          where os.org_id = ? and os.project_id = ? and n.kind = 'api_group'
            and not exists (
              select 1
              from operation_draft active
              join node_draft active_group
                on active_group.node_id = active.node_id
               and active_group.org_id = active.org_id
               and active_group.version_id = active.version_id
              where active.org_id = os.org_id
                and active.project_id = os.project_id
                and active.version_id = os.version_id
                and active.spec_id = os.spec_id
                and active.method = os.method
                and active.path = os.path
                and active_group.removed_at is null
            )
        ),
        q as (select websearch_to_tsquery('simple', faircopy_search_text(?)) as query)
        select c.spec_id, c.method, c.path, c.operation_id, c.summary,
               c.group_node_id, c.group_title, c.group_slug, c.version_id,
               pv.label as version_label, c.draft_row, c.plain_text
        from candidates c
        join product_version pv
          on pv.org_id = c.org_id and pv.project_id = c.project_id and pv.id = c.version_id
        cross join q
        where c.search_vector @@ q.query
        order by ts_rank_cd(c.search_vector, q.query) desc,
                 c.path asc, c.method asc, pv.label asc, c.spec_id asc
        limit ?
        """;
    return dsl.resultQuery(
            sql, orgId.value(), projectId, orgId.value(), projectId, term, SearchInput.LIMIT + 1)
        .fetch(row -> operationHit(row, projectId, term));
  }

  private List<OperationHit> readerOperations(OrgId orgId, UUID projectId, String term) {
    String sql =
        """
        with q as (select websearch_to_tsquery('simple', faircopy_search_text(?)) as query)
        select os.spec_id, os.method, os.path, os.operation_id, os.summary,
               ns.node_id as group_node_id, ns.title as group_title, ns.slug as group_slug,
               os.version_id, pv.label as version_label, false as draft_row, os.plain_text
        from operation_snapshot os
        join node_snapshot ns
          on ns.node_id = os.node_id and ns.org_id = os.org_id
         and ns.version_id = os.version_id
        join node n on n.id = os.node_id and n.org_id = os.org_id
        join product_version pv
          on pv.org_id = os.org_id and pv.project_id = os.project_id and pv.id = os.version_id
        cross join q
        where os.org_id = ? and os.project_id = ? and n.kind = 'api_group'
          and n.visibility in ('internal', 'public')
          and os.search_vector @@ q.query
        order by ts_rank_cd(os.search_vector, q.query) desc,
                 os.path asc, os.method asc, pv.label asc, os.spec_id asc
        limit ?
        """;
    return dsl.resultQuery(sql, term, orgId.value(), projectId, SearchInput.LIMIT + 1)
        .fetch(row -> operationHit(row, projectId, term));
  }

  private static PageHit pageHit(Record row, UUID projectId, String term) {
    UUID nodeId = row.get(Columns.uuid("node_id"));
    UUID versionId = row.get(Columns.uuid("version_id"));
    boolean draft = Boolean.TRUE.equals(row.get(DSL.field(DSL.name("draft_row"), Boolean.class)));
    String title = row.get(Columns.text("title"));
    String plainText = row.get(Columns.text("plain_text"));
    return new PageHit(
        nodeId,
        title,
        row.get(Columns.text("slug")),
        versionId,
        row.get(Columns.text("version_label")),
        Snippets.of(title, plainText, term),
        draft ? "draft" : "published",
        pageUrl(projectId, versionId, nodeId));
  }

  private static OperationHit operationHit(Record row, UUID projectId, String term) {
    UUID versionId = row.get(Columns.uuid("version_id"));
    UUID groupNodeId = row.get(Columns.uuid("group_node_id"));
    boolean draft = Boolean.TRUE.equals(row.get(DSL.field(DSL.name("draft_row"), Boolean.class)));
    return new OperationHit(
        row.get(Columns.uuid("spec_id")),
        row.get(Columns.text("method")),
        row.get(Columns.text("path")),
        row.get(Columns.text("operation_id")),
        row.get(Columns.text("summary")),
        groupNodeId,
        row.get(Columns.text("group_title")),
        row.get(Columns.text("group_slug")),
        versionId,
        row.get(Columns.text("version_label")),
        Snippets.of(row.get(Columns.text("plain_text")), term),
        draft ? "draft" : "published",
        operationUrl(projectId, versionId, groupNodeId));
  }

  private static String pageUrl(UUID projectId, UUID versionId, UUID nodeId) {
    return "/projects/" + projectId + "/versions/" + versionId + "/pages/" + nodeId;
  }

  private static String operationUrl(UUID projectId, UUID versionId, UUID groupNodeId) {
    return "/projects/" + projectId + "/versions/" + versionId + "#group-" + groupNodeId;
  }
}
