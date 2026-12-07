package faircopy.content.draft;

/** 保存草稿时只抽取纯文本，检索向量由数据库根据这一列生成。 */
public final class MarkdownPlainText {

  private MarkdownPlainText() {}

  public static String extract(String markdown) {
    if (markdown == null || markdown.isEmpty()) {
      return "";
    }
    String text = markdown.replace("\r\n", "\n").replace('\r', '\n');
    text = text.replaceAll("(?m)^```[A-Za-z0-9_-]*\\s*$", " ");
    text = text.replaceAll("`([^`]*)`", "$1");
    text = text.replaceAll("!\\[([^\\]]*)]\\([^)]*\\)", "$1");
    text = text.replaceAll("\\[([^\\]]*)]\\([^)]*\\)", "$1");
    text = text.replaceAll("(?m)^#{1,6}\\s*", "");
    text = text.replaceAll("(?m)^>\\s?", "");
    text = text.replaceAll("(?m)^\\s*([-*+]|\\d+\\.)\\s+", "");
    text = text.replaceAll("[*_~]+", "");
    text = text.replaceAll("<[^>\\n]+>", " ");
    text = text.replaceAll("\\s+", " ").trim();
    return text;
  }
}
