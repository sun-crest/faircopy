package faircopy.spec.detail;

import java.util.List;

/** 从 OpenAPI 操作提取出的请求/响应详情，随草稿导入并在发布时冻结。 */
public record OperationDetails(
    List<OperationParameter> parameters,
    OperationRequestBody requestBody,
    List<OperationResponse> responses) {

  public OperationDetails {
    parameters = parameters == null ? List.of() : List.copyOf(parameters);
    responses = responses == null ? List.of() : List.copyOf(responses);
  }

  public static OperationDetails empty() {
    return new OperationDetails(List.of(), null, List.of());
  }
}
