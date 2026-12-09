package faircopy.content.published;

import faircopy.identity.OrgId;
import java.util.List;
import java.util.UUID;

/** 已发布快照的读取端口。门户只依赖这个包。 */
public interface PublishedDocuments {

  List<PublishedPage> list(OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly);

  /** 已发布的 API 分组。门户用它和页面一起组成导航。 */
  List<PublishedGroup> groups(OrgId orgId, UUID projectId, UUID versionId, boolean publicOnly);
}
