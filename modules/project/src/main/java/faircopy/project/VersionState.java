package faircopy.project;

import java.time.OffsetDateTime;
import java.util.UUID;

public record VersionState(
    UUID id, String label, boolean published, OffsetDateTime publishedAt, boolean latest) {}
