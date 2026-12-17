package faircopy.search;

/** 搜索词的统一入口：空串、NUL 和超长输入都在这里收口，查询实现只接受已归一化的文本。 */
public final class SearchInput {

  /** 每次搜索每类结果的条数上限。 */
  public static final int LIMIT = 20;

  private static final int MAX_CODE_POINTS = 200;

  private SearchInput() {}

  /** 去掉首尾空白和 PostgreSQL 不接受的 NUL。超过上限的输入整段视为空查询， 避免截断后的前缀匹配出与用户输入无关的结果。 */
  public static String normalize(String raw) {
    if (raw == null) {
      return "";
    }
    String trimmed = raw.replace("\u0000", "").strip();
    if (trimmed.codePointCount(0, trimmed.length()) > MAX_CODE_POINTS) {
      return "";
    }
    return trimmed;
  }
}
