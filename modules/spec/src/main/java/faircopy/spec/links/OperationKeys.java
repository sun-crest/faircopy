package faircopy.spec.links;

import java.util.Locale;
import java.util.UUID;

/** 操作链接的映射键。与 Web 解析 operation: 链接的规则一致。 */
public final class OperationKeys {

  private OperationKeys() {}

  /** specId/大写 method/去掉一个前导斜杠的 path。 */
  public static String key(UUID specId, String method, String path) {
    String normalizedMethod = method == null ? "" : method.toUpperCase(Locale.ROOT);
    String normalizedPath = path == null ? "" : path;
    if (normalizedPath.startsWith("/")) {
      normalizedPath = normalizedPath.substring(1);
    }
    return specId + "/" + normalizedMethod + "/" + normalizedPath;
  }
}
