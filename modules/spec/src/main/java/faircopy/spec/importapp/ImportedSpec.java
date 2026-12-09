package faircopy.spec.importapp;

import java.util.List;
import java.util.UUID;

/** 导入提交后的结果。groups 是这次导入留在草稿树上的 API 分组。 */
public record ImportedSpec(UUID specId, String label, int operationCount, List<SpecGroup> groups) {}
