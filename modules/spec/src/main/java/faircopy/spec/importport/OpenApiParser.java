package faircopy.spec.importport;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.util.ArrayList;
import java.util.List;

/** 导入端口。Jackson 2 与 swagger-parser 只允许出现在这个包。 */
public final class OpenApiParser {

  private OpenApiParser() {}

  public static ParsedSpec parse(String document) {
    SwaggerParseResult result = new OpenAPIV3Parser().readContents(document);
    List<String> messages = result.getMessages() == null ? List.of() : result.getMessages();
    OpenAPI openApi = result.getOpenAPI();
    if (openApi == null || !messages.isEmpty()) {
      throw new OpenApiRejectedException(
          messages.isEmpty() ? List.of("OpenAPI document was rejected") : messages);
    }
    String label = "";
    if (openApi.getInfo() != null && openApi.getInfo().getTitle() != null) {
      label = openApi.getInfo().getTitle();
    }
    List<ParsedOperation> operations = new ArrayList<>();
    if (openApi.getPaths() != null) {
      openApi.getPaths().forEach((path, item) -> operations.addAll(operationsOf(path, item)));
    }
    return new ParsedSpec(label, List.copyOf(operations));
  }

  private static List<ParsedOperation> operationsOf(String path, PathItem item) {
    List<ParsedOperation> operations = new ArrayList<>();
    item.readOperationsMap()
        .forEach(
            (method, operation) -> operations.add(toOperation(method.name(), path, operation)));
    return operations;
  }

  private static ParsedOperation toOperation(String method, String path, Operation operation) {
    List<String> tags = operation.getTags() == null ? List.of() : List.copyOf(operation.getTags());
    return new ParsedOperation(
        method,
        path,
        operation.getOperationId(),
        operation.getSummary(),
        operation.getDescription(),
        tags);
  }
}
