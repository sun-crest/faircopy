package faircopy.spec.detail;

import java.util.List;

/** 操作的请求体：是否必填、说明与各 media type 的内容。 */
public record OperationRequestBody(
    boolean required, String description, List<OperationContent> contents) {

  public OperationRequestBody {
    contents = contents == null ? List.of() : List.copyOf(contents);
  }
}
