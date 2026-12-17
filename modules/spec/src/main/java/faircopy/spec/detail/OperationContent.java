package faircopy.spec.detail;

import java.util.List;

/** 某个 media type 下的响应/请求体内容。 */
public record OperationContent(
    String mediaType, String schemaType, List<OperationField> fields, String example) {

  public OperationContent {
    fields = fields == null ? List.of() : List.copyOf(fields);
  }
}
