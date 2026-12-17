"use client";

import Link from "next/link";
import { useState, type FormEvent } from "react";
import { api, ApiError } from "@/lib/api";
import type {
  SearchOperationHit,
  SearchPageHit,
  SearchResults,
} from "@/lib/types";
import { Badge } from "./ui/badge";
import { Button } from "./ui/button";
import { Icon } from "./ui/icon";

const METHOD_CLASS: Record<string, string> = {
  GET: "method-get",
  POST: "method-post",
  PUT: "method-put",
  PATCH: "method-patch",
  DELETE: "method-delete",
};

function methodClass(method: string): string {
  return METHOD_CLASS[method.toUpperCase()] ?? "method-neutral";
}

/** 工作区搜索入口。结果由服务端按项目、版本和角色过滤，前端只展示。 */
export function ProjectSearch({ projectId }: { projectId: string }) {
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<SearchResults | null>(null);
  const [error, setError] = useState("");
  const [searching, setSearching] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setResults(null);
    setSearching(true);
    try {
      const term = query.trim();
      const next = await api<SearchResults>(
        `/api/projects/${projectId}/search${term ? `?q=${encodeURIComponent(term)}` : ""}`,
      );
      setResults(next);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        window.location.assign("/");
        return;
      }
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有完成搜索",
      );
    } finally {
      setSearching(false);
    }
  }

  function clear() {
    setQuery("");
    setResults(null);
    setError("");
  }

  const total = results
    ? results.pages.length + results.operations.length
    : 0;

  return (
    <section className="card card-pad search-panel" aria-label="搜索本项目">
      <div>
        <h2
          style={{
            fontFamily: "var(--font-serif)",
            fontWeight: 500,
            fontSize: 23,
          }}
        >
          搜索本项目
        </h2>
        <p className="muted" style={{ fontSize: 13, marginTop: 4 }}>
          限当前项目、可跨版本，包含草稿与已发布。按角色过滤：内部读者看不到草稿。
        </p>
      </div>

      <form className="search-bar" role="search" onSubmit={submit}>
        <div className="input-wrap">
          <Icon name="i-search" />
          <input
            className="input"
            type="text"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="搜索页面标题、正文或 API 操作…"
            aria-label="搜索本项目"
          />
        </div>
        <Button type="submit" variant="primary" disabled={searching}>
          {searching ? "搜索中…" : "搜索"}
        </Button>
        {results ? (
          <Button variant="ghost" disabled={searching} onClick={clear}>
            清除
          </Button>
        ) : null}
      </form>

      {error ? (
        <div className="banner banner-warn" role="alert">
          <Icon name="i-alert" />
          <div className="grow">{error}</div>
        </div>
      ) : null}

      {searching ? (
        <div className="result-empty" role="status" aria-live="polite">
          <Icon name="i-search" />
          <strong>正在搜索…</strong>
          <div>正在查询当前项目的页面与 API 操作。</div>
        </div>
      ) : null}

      {!searching && results ? (
        <>
          <div className="result-meta-row">
            <span>
              {total === 0
                ? "没有结果"
                : results.truncated
                  ? `至少 ${total} 条结果`
                  : `找到 ${total} 条结果`}
            </span>
            <span>按相关度排序 · 最多显示 20 条页面与 20 条操作</span>
          </div>
          {results.truncated ? (
            <div className="banner banner-info" role="status">
              <Icon name="i-info" size="sm" />
              <div className="grow">
                结果已截断，只显示前 20 条页面和前 20 条操作。
              </div>
            </div>
          ) : null}
          {total === 0 ? (
            <div className="result-empty">
              <Icon name="i-search-empty" />
              <strong>没有找到相关结果</strong>
              换一个更短的关键词再试试。
            </div>
          ) : (
            <div className="result-list">
              {results.pages.length > 0 ? (
                <>
                  <h3 className="search-group-title">页面</h3>
                  {results.pages.map((hit) => (
                    <PageResult
                      key={`${hit.versionId}-${hit.nodeId}`}
                      hit={hit}
                    />
                  ))}
                </>
              ) : null}
              {results.operations.length > 0 ? (
                <>
                  <h3 className="search-group-title">API 操作</h3>
                  {results.operations.map((hit) => (
                    <OperationResult
                      key={`${hit.versionId}-${hit.specId}-${hit.method}-${hit.path}`}
                      hit={hit}
                    />
                  ))}
                </>
              ) : null}
            </div>
          )}
        </>
      ) : null}
    </section>
  );
}

function PageResult({ hit }: { hit: SearchPageHit }) {
  return (
    <Link className="result-item" href={hit.url}>
      <div className="result-kind">
        <Badge variant={hit.source === "draft" ? "draft" : "published"}>
          {hit.source === "draft" ? "草稿" : "已发布"}
        </Badge>
        <span>版本 {hit.versionLabel}</span>
        <span>·</span>
        <span>/{hit.slug}</span>
      </div>
      <div className="result-title">{hit.title}</div>
      {hit.snippet ? (
        <div className="result-snippet">{hit.snippet}</div>
      ) : null}
    </Link>
  );
}

function OperationResult({ hit }: { hit: SearchOperationHit }) {
  return (
    <Link className="result-item" href={hit.url}>
      <div className="result-kind">
        <Badge variant={hit.source === "draft" ? "draft" : "published"}>
          {hit.source === "draft" ? "草稿" : "已发布"}
        </Badge>
        <span>版本 {hit.versionLabel}</span>
        <span>·</span>
        <span>分组 {hit.groupTitle}</span>
      </div>
      <div className="result-title">
        <span className={`method ${methodClass(hit.method)}`}>
          {hit.method}
        </span>
        <span className="result-path">{hit.path}</span>
        {hit.summary ? (
          <span style={{ fontWeight: 500, color: "var(--ink-soft)" }}>
            {hit.summary}
          </span>
        ) : null}
      </div>
      {hit.snippet ? (
        <div className="result-snippet">{hit.snippet}</div>
      ) : null}
    </Link>
  );
}