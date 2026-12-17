package faircopy.spec.importapp;

import java.time.OffsetDateTime;
import java.util.UUID;

/** 工作区里一个版本下的规格行。label 只是标签，规格身份是 specId。 */
public record SpecSummary(
    UUID specId, String label, int operationCount, OffsetDateTime updatedAt) {}
