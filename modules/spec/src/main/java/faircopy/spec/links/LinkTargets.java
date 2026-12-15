package faircopy.spec.links;

import java.util.Map;

/** 当前版本可解析的文档链接目标。只包含可用的目标；不在表里的目标由 Web 渲染为不可用。 页面 key 是 slug，操作 key 是 specId/method/path。 */
public record LinkTargets(Map<String, String> pages, Map<String, String> operations) {

  public LinkTargets {
    pages = Map.copyOf(pages);
    operations = Map.copyOf(operations);
  }
}
