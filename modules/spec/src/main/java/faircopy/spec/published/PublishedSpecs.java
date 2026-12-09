package faircopy.spec.published;

import faircopy.identity.OrgId;
import java.util.List;
import java.util.UUID;

/** 规格的已发布副本。门户只依赖这个包，不依赖导入端口。 */
public interface PublishedSpecs {

  /** 打开一个已发布且公开的 API 分组时，返回它的已发布操作。 */
  List<PublishedOperation> operations(
      OrgId orgId, UUID projectId, UUID versionId, UUID groupNodeId);
}
