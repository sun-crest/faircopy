package faircopy.content.published;

import faircopy.identity.OrgId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 已发布快照的读取端口。门户只依赖这个包。 */
public interface PublishedDocuments {

  List<PublishedPage> list(OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly);

  /** 已发布的 API 分组。门户用它和页面一起组成导航。 */
  List<PublishedGroup> groups(OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly);

  /** 工作区的已发布视图按节点读一页。只读快照，不区分内部或公开。 */
  Optional<PublishedPage> find(OrgId orgId, UUID projectId, UUID versionId, UUID nodeId);

  /** 该版本是否存在任何已发布且公开的节点快照。门户搜索用它判断是否整体不存在。 */
  boolean hasPublicContent(OrgId orgId, UUID projectId, UUID versionId);
}
