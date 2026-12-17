package faircopy.spec.detail;

/** 请求体或响应对象 Schema 的顶层字段。 */
public record OperationField(String name, String type, boolean required, String description) {}
