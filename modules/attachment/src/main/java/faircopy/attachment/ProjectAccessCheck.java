package faircopy.attachment;

import faircopy.identity.OrgId;
import faircopy.identity.UserId;
import java.util.UUID;

/** 项目权限端口。项目角色的规则属于项目模块，附件模块只消费结论。 */
public interface ProjectAccessCheck {

  boolean projectExists(OrgId orgId, UUID projectId);

  boolean isWriter(OrgId orgId, UUID projectId, UserId userId);

  boolean isWriterInAnyProject(OrgId orgId, UserId userId);
}
