package faircopy.search;

/**
 * 搜索结果片段。只从当前读者有权读取的那一行原文里截取，不依赖 ts_headline 的分词。 中文正文里没有空格，ts_headline
 * 的按词窗口会把整篇正文当成一个词；这里按查询词在原文中的位置截取。
 */
public final class Snippets {

  private static final int BEFORE = 40;
  private static final int AFTER = 80;
  private static final int MAX_CODE_POINTS = 160;

  private Snippets() {}

  /** 页面片段把标题放在正文前面，标题命中时片段里也能看到标题。 */
  public static String of(String title, String text, String query) {
    String body = normalizeSpace(text);
    String heading = normalizeSpace(title);
    String document = heading.isEmpty() ? body : body.isEmpty() ? heading : heading + " " + body;
    if (document.isEmpty()) {
      return "";
    }
    String term = firstTerm(query);
    int at = term.isEmpty() ? -1 : indexOfIgnoreCase(document, term);
    int start = at < 0 ? 0 : Math.max(0, at - BEFORE);
    int end = at < 0 ? document.length() : Math.min(document.length(), at + term.length() + AFTER);
    if (start > 0 && Character.isLowSurrogate(document.charAt(start))) {
      start--;
    }
    if (end < document.length() && Character.isLowSurrogate(document.charAt(end))) {
      end++;
    }
    String window = document.substring(start, end);
    if (window.codePointCount(0, window.length()) > MAX_CODE_POINTS) {
      int cut = window.offsetByCodePoints(0, MAX_CODE_POINTS);
      window = window.substring(0, cut);
      end = start + cut;
    }
    String trimmed = window.strip();
    if (trimmed.isEmpty()) {
      return "";
    }
    return (start > 0 ? "…" : "") + trimmed + (end < document.length() ? "…" : "");
  }

  /** 操作没有单独标题，plain_text 已经包含 method、path、summary、description 和 tag。 */
  public static String of(String text, String query) {
    return of(null, text, query);
  }

  private static String normalizeSpace(String raw) {
    return raw == null ? "" : raw.replaceAll("\\s+", " ").strip();
  }

  /** 取查询里第一个正向词用于定位。跳过 OR、单独的减号和带引号的短语符号； 负向词不是命中原因，不作为片段定位依据。 */
  private static String firstTerm(String query) {
    String normalized = normalizeSpace(query);
    if (normalized.isEmpty()) {
      return "";
    }
    int quote = normalized.indexOf('"');
    if (quote >= 0) {
      int close = normalized.indexOf('"', quote + 1);
      if (close > quote + 1) {
        return normalized.substring(quote + 1, close).strip();
      }
    }
    for (String token : normalized.split(" ")) {
      if (token.isEmpty() || "or".equalsIgnoreCase(token) || token.startsWith("-")) {
        continue;
      }
      String cleaned = token.replace("\"", "");
      if (!cleaned.isEmpty()) {
        return cleaned;
      }
    }
    return "";
  }

  private static int indexOfIgnoreCase(String text, String term) {
    int last = text.length() - term.length();
    for (int i = 0; i <= last; i++) {
      if (text.regionMatches(true, i, term, 0, term.length())) {
        return i;
      }
    }
    return -1;
  }
}
