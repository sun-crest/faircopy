package faircopy.content.workspace;

import java.util.UUID;

public record PageItem(
    UUID nodeId,
    String title,
    String slug,
    String body,
    String visibility,
    boolean published,
    String authorName) {}
