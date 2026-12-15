package faircopy.content.published;

import faircopy.identity.OrgId;
import java.util.UUID;

/** 已发布快照里的附件引用。附件模块据此决定内部读者是否可读。 */
public interface PublishedAttachments {

  /** 本组织任意已发布快照的正文或操作描述里是否出现这个规范地址。 */
  boolean referencedInAnySnapshot(OrgId orgId, String reference);

  /** 该项目可见性为公开的节点正文或公开分组操作描述里是否出现这个规范地址。 */
  boolean referencedInPublicSnapshot(OrgId orgId, UUID projectId, String reference);
}
