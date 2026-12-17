package faircopy.search.published;

import faircopy.identity.OrgId;
import faircopy.search.SearchResults;
import java.util.UUID;

/** 已发布且按可见性过滤的搜索。只读 node_snapshot 与 operation_snapshot，不依赖草稿查询。 */
public interface PublishedSearch {

  SearchResults search(
      OrgId orgId, UUID projectId, UUID versionId, String versionLabel, String query);
}
