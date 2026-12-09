package faircopy.spec.importport;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.util.ArrayList;
import java.util.List;

/** 导入端口。Jackson 2 与 swagger-parser 只允许出现在这个包。 */
public final class OpenApiParser {

  private OpenApiParser() {}

  public static ParsedSpec parse(String document) {
    // 只解析这一份正文，不展开任何外部引用：单参数 readContents 会强制 resolve，
    // 相对 $ref 会读进程工作目录下的文件，绝对路径直接读盘，http(s) $ref 会发起请求。
    ParseOptions options = new ParseOptions();
    options.setResolve(false);
    options.setResolveFully(false);
    options.setResolveCombinators(false);
    options.setSafelyResolveURL(true);
    SwaggerParseResult result = new OpenAPIV3Parser().readContents(document, null, options);
    List<String> messages = result.getMessages() == null ? List.of() : result.getMessages();
    OpenAPI openApi = result.getOpenAPI();
    if (openApi == null || !messages.isEmpty()) {
      throw new OpenApiRejectedException(
          messages.isEmpty() ? List.of("这份 OpenAPI 无法解析") : messages);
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
    if (item.get$ref() != null) {
      throw new OpenApiRejectedException(
          List.of("不支持引用外部文件，请粘贴一份已展开的 OpenAPI 文档"));
    }
    List<ParsedOperation> operations = new ArrayList<>();
    item.readOperationsMap()
        .forEach(
            (method, operation) -> operations.add(toOperation(method.name(), path, operation)));
    return operations;
  }

  private static ParsedOperation toOperation(String method, String path, Operation operation) {
    List<String> tags =
        operation.getTags() == null
            ? List.of()
            : operation.getTags().stream()
                .filter(tag -> tag != null && !tag.isBlank())
                .toList();
    return new ParsedOperation(
        method,
        path,
        operation.getOperationId(),
        operation.getSummary(),
        operation.getDescription(),
        tags);
  }
}
