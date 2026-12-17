"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import {
  useCallback,
  useEffect,
  useId,
  useRef,
  useState,
  type KeyboardEvent,
} from "react";
import { api, ApiError } from "@/lib/api";
import type { PortalSearch as PortalSearchResult } from "@/lib/types";
import { Badge } from "@/components/ui/badge";
import { Icon } from "@/components/ui/icon";
import { Modal } from "@/components/ui/modal";

export type PortalSearchProps = {
  open: boolean;
  onClose: () => void;
  version: string;
  displayName: string;
  /** 同一页面内跳转到操作锚点前通知门户展开对应卡片。 */
  onNavigate?: (url: string) => void;
};

export function methodClass(method: string): string {
  switch (method.toUpperCase()) {
    case "GET":
      return "method-get";
    case "POST":
      return "method-post";
    case "PUT":
      return "method-put";
    case "PATCH":
      return "method-patch";
    case "DELETE":
      return "method-delete";
    default:
      return "method-neutral";
  }
}

const SEARCH_DEBOUNCE_MS = 180;

export function PortalSearch({
  open,
  onClose,
  version,
  displayName,
  onNavigate,
}: PortalSearchProps) {
  const router = useRouter();
  const listId = useId();
  const inputRef = useRef<HTMLInputElement>(null);
  const itemRefs = useRef<Array<HTMLAnchorElement | null>>([]);
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<PortalSearchResult | null>(null);
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [activeIndex, setActiveIndex] = useState(0);

  useEffect(() => {
    if (open) return;
    setQuery("");
    setResults(null);
    setError("");
    setLoading(false);
    setActiveIndex(0);
  }, [open]);

  useEffect(() => {
    if (!open) return;
    let cancelled = false;
    const term = query.trim();
    setLoading(true);
    setError("");

    const timer = setTimeout(
      () => {
        const params = new URLSearchParams();
        if (term) params.set("q", term);
        params.set("version", version);
        api<PortalSearchResult>(`/api/portal/search?${params.toString()}`)
          .then((next) => {
            if (cancelled) return;
            setResults(next);
            setActiveIndex(0);
          })
          .catch((caught: unknown) => {
            if (cancelled) return;
            setResults(null);
            setError(
              caught instanceof ApiError && caught.status === 404
                ? "没有找到。"
                : "没有完成搜索",
            );
          })
          .finally(() => {
            if (!cancelled) setLoading(false);
          });
      },
      term ? SEARCH_DEBOUNCE_MS : 0,
    );

    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [open, query, version]);

  const pages = results?.results.pages ?? [];
  const operations = results?.results.operations ?? [];
  const total = pages.length + operations.length;
  const term = query.trim();

  const flat = [
    ...pages.map((hit) => ({
      key: `page-${hit.versionId}-${hit.nodeId}`,
      url: hit.url,
    })),
    ...operations.map((hit) => ({
      key: `op-${hit.versionId}-${hit.specId}-${hit.method}-${hit.path}`,
      url: hit.url,
    })),
  ];
  const activeItem = flat[activeIndex];

  useEffect(() => {
    if (!open) return;
    itemRefs.current[activeIndex]?.scrollIntoView({ block: "nearest" });
  }, [activeIndex, open, results]);

  const navigate = useCallback(
    (url: string) => {
      onNavigate?.(url);
      onClose();
      router.push(url);
    },
    [onClose, onNavigate, router],
  );

  function handleInputKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === "Escape") {
      event.preventDefault();
      onClose();
      return;
    }
    if (event.key === "ArrowDown" || event.key === "ArrowUp") {
      event.preventDefault();
      if (total === 0) return;
      setActiveIndex((current) =>
        event.key === "ArrowDown"
          ? Math.min(current + 1, total - 1)
          : Math.max(current - 1, 0),
      );
      return;
    }
    if (event.key === "Enter") {
      event.preventDefault();
      if (loading || !activeItem) return;
      navigate(activeItem.url);
    }
  }

  const scopeVersion = results?.version ?? version;
  let scopeText = `仅在当前版本（${scopeVersion}）的已发布公开内容中搜索`;
  if (loading) {
    scopeText = "正在搜索…";
  } else if (results) {
    if (results.results.truncated) {
      scopeText = `结果较多，只显示前 20 条页面和前 20 条操作 · ${scopeText}`;
    } else if (total > 0) {
      scopeText = `找到 ${total} 条结果 · ${scopeText}`;
    } else if (term) {
      scopeText = `没有找到匹配内容 · ${scopeText}`;
    }
  }

  const activeDescendant =
    activeItem && results ? `${listId}-item-${activeIndex}` : undefined;

  return (
    <Modal
      open={open}
      onClose={onClose}
      hideHeader
      showCloseButton={false}
      ariaLabel="搜索当前版本文档"
      className="search-dialog"
      bodyClassName="search-dialog-body"
      bodyStyle={{ gap: 0 }}
      initialFocusRef={inputRef}
    >
      <div className="search-input-row">
        <Icon name="i-search" />
        <input
          ref={inputRef}
          type="text"
          value={query}
          onChange={(event) => {
            setQuery(event.target.value);
            setActiveIndex(0);
          }}
          onKeyDown={handleInputKeyDown}
          placeholder="搜索页面正文或 API 操作…"
          aria-label="搜索当前版本文档"
          aria-controls={listId}
          aria-activedescendant={activeDescendant}
          autoComplete="off"
        />
        <span className="kbd">Esc</span>
      </div>
      <div className="search-scope">
        <Icon name="i-layers" size="sm" />
        <span>{scopeText}</span>
      </div>
      <div
        className="search-results"
        id={listId}
        role={total > 0 ? "listbox" : undefined}
        aria-label={total > 0 ? "搜索结果" : undefined}
      >
        {error ? (
          <div className="search-empty" role="alert">
            {error}
          </div>
        ) : loading && total === 0 ? (
          <div className="search-empty">搜索中…</div>
        ) : !results ? (
          <div className="search-empty">搜索中…</div>
        ) : total === 0 ? (
          <div className="search-empty">
            {term
              ? `没有找到与 “${term}” 相关的页面或 API 操作。`
              : "输入关键词搜索当前版本的页面与 API 操作。"}
          </div>
        ) : (
          <>
            {pages.length > 0 ? (
              <>
                <div className="search-group-title">页面</div>
                {pages.map((hit, index) => {
                  const active = index === activeIndex;
                  return (
                    <Link
                      key={`${hit.versionId}-${hit.nodeId}`}
                      id={`${listId}-item-${index}`}
                      ref={(element) => {
                        itemRefs.current[index] = element;
                      }}
                      href={hit.url}
                      className={`search-item${active ? " active" : ""}`}
                      role="option"
                      aria-selected={active}
                      tabIndex={-1}
                      onMouseEnter={() => setActiveIndex(index)}
                      onClick={() => {
                        onNavigate?.(hit.url);
                        onClose();
                      }}
                    >
                      <span className="search-item-icon">
                        <Icon name="i-file" />
                      </span>
                      <span className="search-item-main">
                        <span className="search-item-title">
                          {hit.title}
                          <Badge variant="neutral">指南</Badge>
                        </span>
                        <span className="search-item-sub">
                          版本 {hit.versionLabel} · /{hit.slug}
                        </span>
                        {hit.snippet ? (
                          <span className="search-item-snippet">
                            {hit.snippet}
                          </span>
                        ) : null}
                      </span>
                      <span className="enter">↵</span>
                    </Link>
                  );
                })}
              </>
            ) : null}
            {operations.length > 0 ? (
              <>
                <div className="search-group-title">API 操作</div>
                {operations.map((hit, offset) => {
                  const index = pages.length + offset;
                  const active = index === activeIndex;
                  return (
                    <Link
                      key={`${hit.versionId}-${hit.specId}-${hit.method}-${hit.path}`}
                      id={`${listId}-item-${index}`}
                      ref={(element) => {
                        itemRefs.current[index] = element;
                      }}
                      href={hit.url}
                      className={`search-item${active ? " active" : ""}`}
                      role="option"
                      aria-selected={active}
                      tabIndex={-1}
                      onMouseEnter={() => setActiveIndex(index)}
                      onClick={() => {
                        onNavigate?.(hit.url);
                        onClose();
                      }}
                    >
                      <span className="search-item-icon api">
                        <Icon name="i-braces" />
                      </span>
                      <span className="search-item-main">
                        <span className="search-item-title">
                          <span
                            className={`method ${methodClass(hit.method)}`}
                          >
                            {hit.method}
                          </span>
                          <span className="mono">{hit.path}</span>
                        </span>
                        <span className="search-item-sub">
                          {[hit.summary, `分组 ${hit.groupTitle}`, `版本 ${hit.versionLabel}`]
                            .filter(Boolean)
                            .join(" · ")}
                        </span>
                        {hit.snippet ? (
                          <span className="search-item-snippet">
                            {hit.snippet}
                          </span>
                        ) : null}
                      </span>
                      <span className="enter">↵</span>
                    </Link>
                  );
                })}
              </>
            ) : null}
          </>
        )}
      </div>
      <div className="search-foot">
        <span className="hint">
          <span className="kbd">↑</span>
          <span className="kbd">↓</span> 选择
        </span>
        <span className="hint">
          <span className="kbd">↵</span> 打开
        </span>
        <span className="hint">
          <span className="kbd">Esc</span> 关闭
        </span>
        <span className="hint right">
          范围：{displayName} · {scopeVersion}
        </span>
      </div>
    </Modal>
  );
}