package faircopy.portal;

import faircopy.search.SearchResults;

/** 门户当前可见版本的搜索结果。version 是解析后的版本标签，不是客户端原样参数。 */
public record PortalSearch(String version, SearchResults results) {}
