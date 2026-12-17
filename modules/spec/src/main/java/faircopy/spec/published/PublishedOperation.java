package faircopy.spec.published;

import faircopy.spec.detail.OperationDetails;
import java.util.List;

/** 操作快照里的字段。身份是 spec id 加 method 加 path，operationId 只是标签。 */
public record PublishedOperation(
    String method,
    String path,
    String operationId,
    String summary,
    String description,
    List<String> tags,
    OperationDetails details) {

  public PublishedOperation {
    details = details == null ? OperationDetails.empty() : details;
  }
}
