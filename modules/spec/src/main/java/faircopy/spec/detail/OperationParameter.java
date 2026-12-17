package faircopy.spec.detail;

/** 操作参数：路径、查询、请求头或 Cookie 参数。 */
public record OperationParameter(
    String name, String in, boolean required, String description, String type) {}
