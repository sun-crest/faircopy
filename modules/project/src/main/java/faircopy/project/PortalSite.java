package faircopy.project;

import faircopy.identity.OrgId;
import java.util.UUID;

public record PortalSite(
    OrgId orgId,
    UUID projectId,
    String displayName,
    UUID logoAttachmentId,
    String primaryColor,
    UUID latestVersionId,
    String latestVersionLabel) {}
