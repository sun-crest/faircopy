package faircopy.attachment;

/** 文件名安全处理：去掉路径和控制字符，限制长度，避免落进响应头时注入。 */
final class Filenames {

  private static final int MAX_LENGTH = 200;

  private Filenames() {}

  static String safe(String raw) {
    String name = raw == null ? "" : raw.replace('\\', '/');
    int slash = name.lastIndexOf('/');
    if (slash >= 0) {
      name = name.substring(slash + 1);
    }
    name = name.replaceAll("[\\p{Cc}\"]", "_").trim();
    if (name.isEmpty()) {
      return "attachment";
    }
    if (name.length() <= MAX_LENGTH) {
      return name;
    }
    int dot = name.lastIndexOf('.');
    if (dot > 0 && name.length() - dot <= 20) {
      String extension = name.substring(dot);
      return name.substring(0, MAX_LENGTH - extension.length()) + extension;
    }
    return name.substring(0, MAX_LENGTH);
  }
}
