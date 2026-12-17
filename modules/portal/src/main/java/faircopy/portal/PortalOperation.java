package faircopy.portal;

import faircopy.spec.detail.OperationParameter;
import faircopy.spec.detail.OperationRequestBody;
import faircopy.spec.detail.OperationResponse;
import java.util.List;

/** 门户分组里的公开操作。anchor 由服务端生成，分组页用它作为滚动锚点。 */
public record PortalOperation(
    String method,
    String path,
    String operationId,
    String summary,
    String description,
    List<String> tags,
    String anchor,
    List<OperationParameter> parameters,
    OperationRequestBody requestBody,
    List<OperationResponse> responses) {

  public PortalOperation {
    parameters = parameters == null ? List.of() : List.copyOf(parameters);
    responses = responses == null ? List.of() : List.copyOf(responses);
  }
}
