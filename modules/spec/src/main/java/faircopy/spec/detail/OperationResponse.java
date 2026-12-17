package faircopy.spec.detail;

import java.util.List;

/** 操作的一个响应状态码及其内容。 */
public record OperationResponse(
    String status, String description, List<OperationContent> contents) {

  public OperationResponse {
    contents = contents == null ? List.of() : List.copyOf(contents);
  }
}
