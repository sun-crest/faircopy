package faircopy.project;

import java.util.UUID;

public record ProjectSummary(
    UUID id, String displayName, String hostLabel, String role, String latestVersionLabel) {}
