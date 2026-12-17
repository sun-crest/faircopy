package faircopy.search;

import java.util.List;

public record SearchResults(List<PageHit> pages, List<OperationHit> operations, boolean truncated) {

  public SearchResults {
    pages = List.copyOf(pages);
    operations = List.copyOf(operations);
  }

  public static SearchResults empty() {
    return new SearchResults(List.of(), List.of(), false);
  }

  /** 查询按上限多取一条判断是否截断，再裁掉多取的那条。 */
  public static SearchResults of(List<PageHit> pages, List<OperationHit> operations) {
    boolean truncated = pages.size() > SearchInput.LIMIT || operations.size() > SearchInput.LIMIT;
    return new SearchResults(limited(pages), limited(operations), truncated);
  }

  private static <T> List<T> limited(List<T> rows) {
    return rows.size() > SearchInput.LIMIT ? rows.subList(0, SearchInput.LIMIT) : rows;
  }
}
