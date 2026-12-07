package faircopy.project;

import java.util.UUID;

public record VersionState(UUID id, String label, boolean published, boolean latest) {}
