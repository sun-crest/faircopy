package faircopy.attachment;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Content-Type 安全处理。只接受规范的类型/子类型，去掉参数；HTML、XML、SVG 和脚本类一律降为
 * application/octet-stream，避免附件在平台同源下被浏览器当成页面执行。
 */
final class ContentTypes {

  static final String FALLBACK = "application/octet-stream";

  private static final Pattern TYPE =
      Pattern.compile("^[a-z0-9][a-z0-9!#$&^_.+-]{0,126}/[a-z0-9][a-z0-9!#$&^_.+-]{0,126}$");

  private static final Set<String> ACTIVE =
      Set.of(
          "text/html",
          "application/xhtml+xml",
          "image/svg+xml",
          "text/javascript",
          "application/javascript",
          "application/x-javascript",
          "application/xml",
          "text/xml");

  private ContentTypes() {}

  static String safe(String raw) {
    if (raw == null || raw.isBlank()) {
      return FALLBACK;
    }
    int semicolon = raw.indexOf(';');
    String type = (semicolon >= 0 ? raw.substring(0, semicolon) : raw).trim();
    type = type.toLowerCase(Locale.ROOT);
    if (!TYPE.matcher(type).matches() || ACTIVE.contains(type)) {
      return FALLBACK;
    }
    return type;
  }
}
