package faircopy.spec.detail;

import tools.jackson.databind.ObjectMapper;

/** 操作详情的持久化编解码。应用自身的 JSON 使用 Jackson 3。 */
public final class OperationDetailsCodec {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private OperationDetailsCodec() {}

  public static String toJson(OperationDetails details) {
    try {
      return MAPPER.writeValueAsString(details == null ? OperationDetails.empty() : details);
    } catch (RuntimeException error) {
      throw new IllegalStateException("无法序列化操作详情", error);
    }
  }

  public static OperationDetails fromJson(String json) {
    if (json == null || json.isBlank() || "{}".equals(json.trim())) {
      return OperationDetails.empty();
    }
    try {
      OperationDetails details = MAPPER.readValue(json, OperationDetails.class);
      return details == null ? OperationDetails.empty() : details;
    } catch (RuntimeException error) {
      throw new IllegalStateException("无法解析操作详情", error);
    }
  }
}
