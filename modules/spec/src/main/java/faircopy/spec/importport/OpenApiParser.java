package faircopy.spec.importport;

import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import faircopy.spec.detail.OperationContent;
import faircopy.spec.detail.OperationDetails;
import faircopy.spec.detail.OperationField;
import faircopy.spec.detail.OperationParameter;
import faircopy.spec.detail.OperationRequestBody;
import faircopy.spec.detail.OperationResponse;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 导入端口。Jackson 2 与 swagger-parser 只允许出现在这个包。 */
public final class OpenApiParser {

  private static final ObjectWriter EXAMPLE_JSON =
      new ObjectMapper()
          .writer(
              new DefaultPrettyPrinter(
                  Separators.createDefaultInstance()
                      .withObjectFieldValueSpacing(Separators.Spacing.AFTER)
                      .withArrayValueSpacing(Separators.Spacing.NONE)));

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
      Components components = openApi.getComponents();
      openApi
          .getPaths()
          .forEach((path, item) -> operations.addAll(operationsOf(path, item, components)));
    }
    return new ParsedSpec(label, List.copyOf(operations));
  }

  private static List<ParsedOperation> operationsOf(
      String path, PathItem item, Components components) {
    if (item.get$ref() != null) {
      throw new OpenApiRejectedException(List.of("不支持引用外部文件，请粘贴一份已展开的 OpenAPI 文档"));
    }
    List<ParsedOperation> operations = new ArrayList<>();
    item.readOperationsMap()
        .forEach(
            (method, operation) ->
                operations.add(toOperation(method.name(), path, item, operation, components)));
    return operations;
  }

  private static ParsedOperation toOperation(
      String method, String path, PathItem item, Operation operation, Components components) {
    List<String> tags =
        operation.getTags() == null
            ? List.of()
            : operation.getTags().stream().filter(tag -> tag != null && !tag.isBlank()).toList();
    OperationDetails details =
        new OperationDetails(
            parametersOf(item, operation, components),
            requestBodyOf(operation.getRequestBody(), components),
            responsesOf(operation.getResponses(), components));
    return new ParsedOperation(
        method,
        path,
        operation.getOperationId(),
        operation.getSummary(),
        operation.getDescription(),
        tags,
        details);
  }

  private static List<OperationParameter> parametersOf(
      PathItem item, Operation operation, Components components) {
    Map<String, Parameter> merged = new LinkedHashMap<>();
    for (Parameter parameter : safe(item.getParameters())) {
      Parameter resolved = resolveParameter(parameter, components);
      merged.put(resolved.getIn() + "\n" + resolved.getName(), resolved);
    }
    for (Parameter parameter : safe(operation.getParameters())) {
      Parameter resolved = resolveParameter(parameter, components);
      merged.put(resolved.getIn() + "\n" + resolved.getName(), resolved);
    }
    List<OperationParameter> parameters = new ArrayList<>();
    for (Parameter parameter : merged.values()) {
      String type =
          parameter.getSchema() == null
              ? "any"
              : schemaLabel(parameter.getSchema(), components, new HashSet<>(), 0);
      parameters.add(
          new OperationParameter(
              parameter.getName(),
              parameter.getIn(),
              "path".equals(parameter.getIn()) || Boolean.TRUE.equals(parameter.getRequired()),
              parameter.getDescription(),
              type));
    }
    return parameters;
  }

  private static OperationRequestBody requestBodyOf(RequestBody raw, Components components) {
    if (raw == null) {
      return null;
    }
    RequestBody resolved = resolveRequestBody(raw, components);
    return new OperationRequestBody(
        Boolean.TRUE.equals(resolved.getRequired()),
        resolved.getDescription(),
        contentsOf(resolved.getContent(), components));
  }

  private static List<OperationResponse> responsesOf(
      ApiResponses responses, Components components) {
    if (responses == null) {
      return List.of();
    }
    List<OperationResponse> result = new ArrayList<>();
    responses.forEach(
        (status, raw) -> {
          ApiResponse resolved = raw == null ? null : resolveResponse(raw, components);
          result.add(
              new OperationResponse(
                  status,
                  resolved == null ? null : resolved.getDescription(),
                  resolved == null ? List.of() : contentsOf(resolved.getContent(), components)));
        });
    return result;
  }

  private static List<OperationContent> contentsOf(Content content, Components components) {
    if (content == null || content.isEmpty()) {
      return List.of();
    }
    List<OperationContent> result = new ArrayList<>();
    content.forEach(
        (mediaType, value) -> {
          if (value == null) {
            result.add(new OperationContent(mediaType, "any", List.of(), null));
            return;
          }
          Schema raw = value.getSchema();
          Schema resolved = raw == null ? null : resolveSchema(raw, components, new HashSet<>());
          String schemaType =
              raw == null ? "any" : schemaLabel(raw, components, new HashSet<>(), 0);
          List<OperationField> fields =
              resolved == null ? List.of() : fieldsOf(resolved, components);
          result.add(
              new OperationContent(
                  mediaType, schemaType, fields, exampleOf(value, resolved, components)));
        });
    return result;
  }

  private static List<OperationField> fieldsOf(Schema schema, Components components) {
    Map<String, Schema> properties = new LinkedHashMap<>();
    Set<String> required = new LinkedHashSet<>();
    collectObjectSchema(schema, components, properties, required, new HashSet<>());
    if (properties.isEmpty()) {
      return List.of();
    }
    List<OperationField> fields = new ArrayList<>();
    for (Map.Entry<String, Schema> entry : properties.entrySet()) {
      Schema property = entry.getValue();
      String type =
          property == null ? "any" : schemaLabel(property, components, new HashSet<>(), 0);
      String description =
          property == null ? null : descriptionOf(property, components, new HashSet<>());
      fields.add(
          new OperationField(entry.getKey(), type, required.contains(entry.getKey()), description));
    }
    return fields;
  }

  private static void collectObjectSchema(
      Schema schema,
      Components components,
      Map<String, Schema> properties,
      Set<String> required,
      Set<String> seen) {
    Schema resolved = resolveSchema(schema, components, seen);
    if (resolved == null) {
      return;
    }
    if (resolved.getProperties() != null) {
      properties.putAll(resolved.getProperties());
    }
    if (resolved.getRequired() != null) {
      required.addAll(resolved.getRequired());
    }
    for (Schema part : schemaList(resolved.getAllOf())) {
      collectObjectSchema(part, components, properties, required, seen);
    }
  }

  private static String schemaLabel(
      Schema schema, Components components, Set<String> seen, int depth) {
    if (schema == null || depth > 8) {
      return "any";
    }
    if (schema.get$ref() != null) {
      String ref = schema.get$ref();
      String name = componentName(ref, "schemas");
      if (seen.contains(name)) {
        return name;
      }
      Schema target = schemaComponent(components, name, ref);
      Set<String> nextSeen = new HashSet<>(seen);
      nextSeen.add(name);
      if (isObjectSchema(target)) {
        return name;
      }
      return schemaLabel(target, components, nextSeen, depth + 1);
    }
    if (schema.getAllOf() != null && !schema.getAllOf().isEmpty()) {
      return schemaLabel(schemaList(schema.getAllOf()).getFirst(), components, seen, depth + 1);
    }
    if (schema.getOneOf() != null && !schema.getOneOf().isEmpty()) {
      return "oneOf<"
          + String.join(
              " | ",
              schemaList(schema.getOneOf()).stream()
                  .map(part -> schemaLabel(part, components, seen, depth + 1))
                  .toList())
          + ">";
    }
    if (schema.getAnyOf() != null && !schema.getAnyOf().isEmpty()) {
      return "anyOf<"
          + String.join(
              " | ",
              schemaList(schema.getAnyOf()).stream()
                  .map(part -> schemaLabel(part, components, seen, depth + 1))
                  .toList())
          + ">";
    }
    String type = schema.getType();
    if (schema.getItems() != null && ("array".equals(type) || type == null)) {
      String item = schemaLabel(schema.getItems(), components, seen, depth + 1);
      return "array<" + item + ">";
    }
    if (type == null) {
      if (schema.getProperties() != null) {
        return "object";
      }
      if (schema.getEnum() != null) {
        return "string";
      }
      return "any";
    }
    if ("object".equals(type)) {
      return "object";
    }
    if (schema.getFormat() != null && !schema.getFormat().isBlank()) {
      return type + " (" + schema.getFormat() + ")";
    }
    return type;
  }

  private static boolean isObjectSchema(Schema schema) {
    if (schema == null) {
      return false;
    }
    return "object".equals(schema.getType())
        || schema.getProperties() != null
        || schema.getAllOf() != null && !schema.getAllOf().isEmpty();
  }

  private static String descriptionOf(Schema schema, Components components, Set<String> seen) {
    if (schema == null) {
      return null;
    }
    if (schema.getDescription() != null && !schema.getDescription().isBlank()) {
      return schema.getDescription();
    }
    if (schema.get$ref() != null) {
      String ref = schema.get$ref();
      String name = componentName(ref, "schemas");
      if (!seen.add(name)) {
        return null;
      }
      return descriptionOf(schemaComponent(components, name, ref), components, seen);
    }
    if (schema.getAllOf() != null && !schema.getAllOf().isEmpty()) {
      return descriptionOf(schemaList(schema.getAllOf()).getFirst(), components, seen);
    }
    return null;
  }

  private static String exampleOf(MediaType mediaType, Schema resolved, Components components) {
    if (mediaType.getExample() != null) {
      return formatExample(mediaType.getExample());
    }
    if (mediaType.getExamples() != null) {
      for (Example example : mediaType.getExamples().values()) {
        Example actual = resolveExample(example, components);
        if (actual != null && actual.getValue() != null) {
          return formatExample(actual.getValue());
        }
      }
    }
    if (resolved != null && resolved.getExample() != null) {
      return formatExample(resolved.getExample());
    }
    return null;
  }

  private static String formatExample(Object value) {
    if (value instanceof String text) {
      return text;
    }
    try {
      return EXAMPLE_JSON.writeValueAsString(value);
    } catch (Exception error) {
      return String.valueOf(value);
    }
  }

  private static Parameter resolveParameter(Parameter raw, Components components) {
    Parameter current = raw;
    Set<String> seen = new HashSet<>();
    while (current != null && current.get$ref() != null) {
      String ref = current.get$ref();
      String name = componentName(ref, "parameters");
      if (!seen.add(name)) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
      current =
          components == null || components.getParameters() == null
              ? null
              : components.getParameters().get(name);
      if (current == null) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
    }
    if (current == null) {
      throw new OpenApiRejectedException(List.of("参数引用无法解析"));
    }
    return current;
  }

  private static RequestBody resolveRequestBody(RequestBody raw, Components components) {
    RequestBody current = raw;
    Set<String> seen = new HashSet<>();
    while (current != null && current.get$ref() != null) {
      String ref = current.get$ref();
      String name = componentName(ref, "requestBodies");
      if (!seen.add(name)) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
      current =
          components == null || components.getRequestBodies() == null
              ? null
              : components.getRequestBodies().get(name);
      if (current == null) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
    }
    if (current == null) {
      throw new OpenApiRejectedException(List.of("请求体引用无法解析"));
    }
    return current;
  }

  private static ApiResponse resolveResponse(ApiResponse raw, Components components) {
    ApiResponse current = raw;
    Set<String> seen = new HashSet<>();
    while (current != null && current.get$ref() != null) {
      String ref = current.get$ref();
      String name = componentName(ref, "responses");
      if (!seen.add(name)) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
      current =
          components == null || components.getResponses() == null
              ? null
              : components.getResponses().get(name);
      if (current == null) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
    }
    if (current == null) {
      throw new OpenApiRejectedException(List.of("响应引用无法解析"));
    }
    return current;
  }

  private static Example resolveExample(Example raw, Components components) {
    Example current = raw;
    Set<String> seen = new HashSet<>();
    while (current != null && current.get$ref() != null) {
      String ref = current.get$ref();
      String name = componentName(ref, "examples");
      if (!seen.add(name)) {
        return null;
      }
      current =
          components == null || components.getExamples() == null
              ? null
              : components.getExamples().get(name);
    }
    return current;
  }

  private static Schema resolveSchema(Schema raw, Components components, Set<String> seen) {
    Schema current = raw;
    while (current != null && current.get$ref() != null) {
      String ref = current.get$ref();
      String name = componentName(ref, "schemas");
      if (!seen.add(name)) {
        return null;
      }
      current = schemaComponent(components, name, ref);
    }
    return current;
  }

  private static Schema schemaComponent(Components components, String name, String ref) {
    Schema target =
        components == null || components.getSchemas() == null
            ? null
            : components.getSchemas().get(name);
    if (target == null) {
      throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
    }
    return target;
  }

  private static String componentName(String ref, String kind) {
    String prefix = "#/components/" + kind + "/";
    if (ref == null || !ref.startsWith(prefix)) {
      if (ref != null && ref.startsWith("#/")) {
        throw new OpenApiRejectedException(List.of("无法解析引用: " + ref));
      }
      throw new OpenApiRejectedException(List.of("不支持引用外部文件，请粘贴一份已展开的 OpenAPI 文档"));
    }
    return ref.substring(prefix.length()).replace("~1", "/").replace("~0", "~");
  }

  private static <T> List<T> safe(List<T> values) {
    return values == null ? List.of() : values;
  }

  private static List<Schema> schemaList(List<?> values) {
    if (values == null) {
      return List.of();
    }
    List<Schema> schemas = new ArrayList<>();
    for (Object value : values) {
      if (value instanceof Schema schema) {
        schemas.add(schema);
      }
    }
    return schemas;
  }
}
