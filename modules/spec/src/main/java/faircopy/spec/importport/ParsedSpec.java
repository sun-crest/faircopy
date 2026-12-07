package faircopy.spec.importport;

import java.util.List;

/** 解析成功后的规格。label 来自 info.title，不是规格身份。 */
public record ParsedSpec(String label, List<ParsedOperation> operations) {}
