package faircopy.project;

import faircopy.identity.OrgId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 主机解析。门户据此得到组织，不接受客户端传入的组织标识。 */
public interface PortalSites {

  Optional<PortalSite> resolve(String hostLabel);

  Optional<PortalVersion> publishedByLabel(OrgId orgId, UUID projectId, String label);

  List<PortalVersion> publishedVersions(OrgId orgId, UUID projectId);
}
