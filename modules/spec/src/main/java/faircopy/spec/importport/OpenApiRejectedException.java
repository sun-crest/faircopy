package faircopy.spec.importport;

import java.util.List;

/** 规格无法解析。调用方必须整次回滚，不留下半份数据。 */
public final class OpenApiRejectedException extends RuntimeException {

  private final List<String> errors;

  public OpenApiRejectedException(List<String> errors) {
    super(errors.isEmpty() ? "OpenAPI document was rejected" : String.join("; ", errors));
    this.errors = List.copyOf(errors);
  }

  public List<String> errors() {
    return errors;
  }
}
