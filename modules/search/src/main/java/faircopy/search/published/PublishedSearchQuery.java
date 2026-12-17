package faircopy.search.published;

import faircopy.identity.Columns;
import faircopy.identity.OrgId;
import faircopy.search.OperationHit;
import faircopy.search.PageHit;
import faircopy.search.SearchInput;
import faircopy.search.SearchResults;
import faircopy.search.Snippets;
import faircopy.spec.links.OperationAnchors;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

/** 门户搜索只读已发布快照。页面要求节点快照存在且可见性为公开；操作要求所属分组仍有快照、 可见性为公开。已发布规格副本不参与查询，因此已下线或内部分组的操作不会被带出来。 */
public final class PublishedSearchQuery implements PublishedSearch {

  private final DSLContext dsl;

  public PublishedSearchQuery(DSLContext dsl) {
    this.dsl = dsl;
  }

  @Override
  public SearchResults search(
      OrgId orgId, UUID projectId, UUID versionId, String versionLabel, String query) {
    String term = SearchInput.normalize(query);
    if (term.isEmpty()) {
      return SearchResults.empty();
    }
    return SearchResults.of(
        pages(orgId, projectId, versionId, versionLabel, term),
        operations(orgId, projectId, versionId, versionLabel, term));
  }

  private List<PageHit> pages(
      OrgId orgId, UUID projectId, UUID versionId, String versionLabel, String term) {
    String sql =
        """
        with q as (select websearch_to_tsquery('simple', faircopy_search_text(?)) as query)
        select ns.node_id, ns.title, ns.slug, ns.version_id, ns.plain_text
        from node_snapshot ns
        join node n on n.id = ns.node_id and n.org_id = ns.org_id
        cross join q
        where ns.org_id = ? and ns.project_id = ? and ns.version_id = ?
          and n.kind = 'page' and n.visibility = 'public'
          and ns.search_vector @@ q.query
        order by ts_rank_cd(ns.search_vector, q.query) desc,
                 ns.title asc, ns.slug asc, ns.node_id asc
        limit ?
        """;
    return dsl.resultQuery(sql, term, orgId.value(), projectId, versionId, SearchInput.LIMIT + 1)
        .fetch(row -> pageHit(row, versionLabel, term));
  }

  private List<OperationHit> operations(
      OrgId orgId, UUID projectId, UUID versionId, String versionLabel, String term) {
    String sql =
        """
        with q as (select websearch_to_tsquery('simple', faircopy_search_text(?)) as query)
        select os.spec_id, os.method, os.path, os.operation_id, os.summary,
               ns.node_id as group_node_id, ns.title as group_title, ns.slug as group_slug,
               os.version_id, os.plain_text
        from operation_snapshot os
        join node_snapshot ns
          on ns.node_id = os.node_id and ns.org_id = os.org_id
         and ns.version_id = os.version_id
        join node n on n.id = os.node_id and n.org_id = os.org_id
        cross join q
        where os.org_id = ? and os.project_id = ? and os.version_id = ?
          and n.kind = 'api_group' and n.visibility = 'public'
          and os.search_vector @@ q.query
        order by ts_rank_cd(os.search_vector, q.query) desc,
                 os.path asc, os.method asc, os.spec_id asc
        limit ?
        """;
    return dsl.resultQuery(sql, term, orgId.value(), projectId, versionId, SearchInput.LIMIT + 1)
        .fetch(row -> operationHit(row, versionLabel, term));
  }

  private static PageHit pageHit(Record row, String versionLabel, String term) {
    String slug = row.get(Columns.text("slug"));
    String title = row.get(Columns.text("title"));
    return new PageHit(
        row.get(Columns.uuid("node_id")),
        title,
        slug,
        row.get(Columns.uuid("version_id")),
        versionLabel,
        Snippets.of(title, row.get(Columns.text("plain_text")), term),
        "published",
        "/v/" + versionLabel + "/" + slug);
  }

  private static OperationHit operationHit(Record row, String versionLabel, String term) {
    String method = row.get(Columns.text("method"));
    String path = row.get(Columns.text("path"));
    String groupSlug = row.get(Columns.text("group_slug"));
    return new OperationHit(
        row.get(Columns.uuid("spec_id")),
        method,
        path,
        row.get(Columns.text("operation_id")),
        row.get(Columns.text("summary")),
        row.get(Columns.uuid("group_node_id")),
        row.get(Columns.text("group_title")),
        groupSlug,
        row.get(Columns.uuid("version_id")),
        versionLabel,
        Snippets.of(row.get(Columns.text("plain_text")), term),
        "published",
        "/v/" + versionLabel + "/" + groupSlug + "#" + OperationAnchors.of(method, path));
  }
}
