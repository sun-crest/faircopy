package faircopy.spec.importport;

import faircopy.spec.detail.OperationDetails;
import java.util.List;

/** 从一份 OpenAPI 取出的操作字段。身份是 method 加 path，operationId 可空。 */
public record ParsedOperation(
    String method,
    String path,
    String operationId,
    String summary,
    String description,
    List<String> tags,
    OperationDetails details) {

  public ParsedOperation {
    details = details == null ? OperationDetails.empty() : details;
  }
}
