package faircopy.project;

import java.util.List;
import java.util.UUID;

public record ProjectDetail(
    UUID id,
    String displayName,
    String hostLabel,
    String role,
    String primaryColor,
    UUID logoAttachmentId,
    List<VersionState> versions) {}
