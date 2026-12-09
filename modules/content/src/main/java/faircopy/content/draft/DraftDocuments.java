package faircopy.content.draft;

import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import java.util.List;
import java.util.UUID;

/** 草稿的读写端口。门户读模型不能依赖这个包。 */
public interface DraftDocuments {

  DraftPage create(
      OrgId orgId,
      UserId actor,
      UUID projectId,
      UUID versionId,
      String title,
      String slug,
      String body);

  DraftPage update(
      OrgId orgId,
      UserId actor,
      UUID projectId,
      UUID versionId,
      UUID nodeId,
      String title,
      String slug,
      String body);

  DraftPage preview(OrgId orgId, UserId actor, UUID projectId, UUID versionId, UUID nodeId);

  List<DraftPage> list(OrgId orgId, UserId actor, UUID projectId, UUID versionId);

  /** 未删除的 API 分组草稿，供版本页列出。 */
  List<DraftGroup> groups(OrgId orgId, UserId actor, UUID projectId, UUID versionId);
}
