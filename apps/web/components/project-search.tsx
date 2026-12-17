"use client";

import Link from "next/link";
import { FormEvent, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type { SearchResults } from "@/lib/types";

/** 工作区搜索入口。结果由服务端按项目、版本和角色过滤，前端只展示。 */
export function ProjectSearch({ projectId }: { projectId: string }) {
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<SearchResults | null>(null);
  const [error, setError] = useState("");
  const [searching, setSearching] = useState(false);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setSearching(true);
    try {
      const term = query.trim();
      setResults(
        await api<SearchResults>(
          `/api/projects/${projectId}/search${term ? `?q=${encodeURIComponent(term)}` : ""}`,
        ),
      );
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有完成搜索");
    } finally {
      setSearching(false);
    }
  }

  const total = results ? results.pages.length + results.operations.length : 0;

  return (
    <section className="stack">
      <h2>搜索</h2>
      <form className="stack" onSubmit={submit}>
        <label>
          搜索本项目
          <input
            type="text"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="页面标题、正文或 API 操作"
          />
        </label>
        <div className="row">
          <button type="submit" disabled={searching}>
            {searching ? "搜索中…" : "搜索"}
          </button>
          {results ? (
            <button
              type="button"
              onClick={() => {
                setQuery("");
                setResults(null);
              }}
            >
              清除
            </button>
          ) : null}
        </div>
      </form>
      <p className="muted">搜索限当前项目，可以跨版本；内部读者看不到草稿。</p>
      {error ? <p className="error">{error}</p> : null}
      {results ? (
        <div className="stack">
          <p className="muted">
            {total === 0
              ? "没有结果。"
              : results.truncated
                ? `至少 ${total} 条结果。`
                : `找到 ${total} 条结果。`}
          </p>
          {results.truncated ? (
            <p className="muted">只显示前 20 条页面和前 20 条操作。</p>
          ) : null}
          {results.pages.length > 0 ? (
            <>
              <h3>页面</h3>
              <ul className="list">
                {results.pages.map((hit) => (
                  <li key={`${hit.versionId}-${hit.nodeId}`}>
                    <Link href={hit.url}>{hit.title}</Link>
                    <div className="muted">
                      版本 {hit.versionLabel} · {hit.source === "draft" ? "草稿" : "已发布"} · /
                      {hit.slug}
                    </div>
                    {hit.snippet ? <p className="muted">{hit.snippet}</p> : null}
                  </li>
                ))}
              </ul>
            </>
          ) : null}
          {results.operations.length > 0 ? (
            <>
              <h3>API 操作</h3>
              <ul className="list">
                {results.operations.map((hit) => (
                  <li key={`${hit.versionId}-${hit.specId}-${hit.method}-${hit.path}`}>
                    <Link href={hit.url}>
                      <code>{hit.method}</code> {hit.path}
                    </Link>
                    <div className="muted">
                      版本 {hit.versionLabel} · 分组 {hit.groupTitle} ·{" "}
                      {hit.source === "draft" ? "草稿" : "已发布"}
                    </div>
                    {hit.summary ? <div>{hit.summary}</div> : null}
                    {hit.snippet ? <p className="muted">{hit.snippet}</p> : null}
                  </li>
                ))}
              </ul>
            </>
          ) : null}
        </div>
      ) : null}
    </section>
  );
}