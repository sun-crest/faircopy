"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import type { CSSProperties } from "react";
import { api, ApiError } from "@/lib/api";
import type { PortalDocument, PortalSearch } from "@/lib/types";
import { MarkdownView } from "./markdown-view";
import { Missing } from "./missing";

export function PortalScreen({ version, slug }: { version?: string; slug?: string }) {
  const [doc, setDoc] = useState<PortalDocument | null>(null);
  const [missing, setMissing] = useState(false);
  const [query, setQuery] = useState("");
  const [results, setResults] = useState<PortalSearch | null>(null);
  const [searchError, setSearchError] = useState("");
  const [searching, setSearching] = useState(false);

  useEffect(() => {
    setResults(null);
    setSearchError("");
  }, [version, slug]);

  useEffect(() => {
    const params = new URLSearchParams();
    if (version) params.set("version", version);
    const query = params.size > 0 ? `?${params.toString()}` : "";
    const path = slug
      ? `/api/portal/pages/${encodeURIComponent(slug)}${query}`
      : `/api/portal${query}`;
    let live = true;
    api<PortalDocument>(path)
      .then((next) => {
        if (live) setDoc(next);
      })
      .catch((error: unknown) => {
        if (!live) return;
        if (error instanceof ApiError && error.status === 404) setMissing(true);
        else setMissing(true);
      });
    return () => {
      live = false;
    };
  }, [version, slug]);

  if (missing) return <Missing />;
  if (!doc) return <main className="shell">正在打开…</main>;

  async function search(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSearchError("");
    setSearching(true);
    try {
      const params = new URLSearchParams();
      const term = query.trim();
      if (term) params.set("q", term);
      if (doc) params.set("version", doc.version);
      setResults(
        await api<PortalSearch>(`/api/portal/search${params.size > 0 ? `?${params}` : ""}`),
      );
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 404) {
        setSearchError("没有找到。");
      } else {
        setSearchError("没有完成搜索");
      }
      setResults(null);
    } finally {
      setSearching(false);
    }
  }

  const total = results ? results.results.pages.length + results.results.operations.length : 0;

  const theme = {
    "--portal-primary": doc.primaryColor ?? "#1c1917",
  } as CSSProperties;

  return (
    <main className="shell portal" style={theme}>
      <header className="portal-head">
        <div className="portal-brand">
          {doc.logoUrl ? (
            <img
              className="portal-logo"
              src={doc.logoUrl}
              alt={`${doc.displayName} Logo`}
            />
          ) : null}
          <h1>{doc.displayName}</h1>
        </div>
        <nav className="row">
          {doc.versions.map((label) => (
            <Link key={label} href={`/v/${encodeURIComponent(label)}`}>
              {label}
              {label === doc.version ? " · 当前" : ""}
            </Link>
          ))}
        </nav>
        <form className="row search-form" onSubmit={search}>
          <label>
            搜索当前版本
            <input
              type="text"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="页面正文或 API 操作"
            />
          </label>
          <button type="submit" disabled={searching}>
            {searching ? "搜索中…" : "搜索"}
          </button>
          {results ? (
            <button
              type="button"
              onClick={() => {
                setQuery("");
                setResults(null);
                setSearchError("");
              }}
            >
              清除
            </button>
          ) : null}
        </form>
        {searchError ? <p className="error">{searchError}</p> : null}
      </header>
      {results ? (
        <section className="stack">
          <h2>搜索结果 · {results.version}</h2>
          <p className="muted">
            {total === 0
              ? "没有结果。"
              : results.results.truncated
                ? `至少 ${total} 条结果。`
                : `找到 ${total} 条结果。`}
          </p>
          {results.results.truncated ? (
            <p className="muted">只显示前 20 条页面和前 20 条操作。</p>
          ) : null}
          {results.results.pages.length > 0 ? (
            <ul className="list">
              {results.results.pages.map((hit) => (
                <li key={`${hit.versionId}-${hit.nodeId}`}>
                  <Link href={hit.url}>{hit.title}</Link>
                  <div className="muted">
                    版本 {hit.versionLabel} · /{hit.slug}
                  </div>
                  {hit.snippet ? <p className="muted">{hit.snippet}</p> : null}
                </li>
              ))}
            </ul>
          ) : null}
          {results.results.operations.length > 0 ? (
            <ul className="list">
              {results.results.operations.map((hit) => (
                <li key={`${hit.versionId}-${hit.specId}-${hit.method}-${hit.path}`}>
                  <Link href={hit.url}>
                    <code>{hit.method}</code> {hit.path}
                  </Link>
                  <div className="muted">
                    版本 {hit.versionLabel} · 分组 {hit.groupTitle}
                  </div>
                  {hit.summary ? <div>{hit.summary}</div> : null}
                  {hit.snippet ? <p className="muted">{hit.snippet}</p> : null}
                </li>
              ))}
            </ul>
          ) : null}
        </section>
      ) : null}
      <div className="layout">
        <nav>
          <ul className="list">
            {doc.nav.map((item) => (
              <li key={item.slug}>
                <Link href={`/v/${encodeURIComponent(doc.version)}/${encodeURIComponent(item.slug)}`}>
                  {item.title}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
        <article>
          {doc.page ? (
            <>
              <h2>{doc.page.title}</h2>
              <MarkdownView source={doc.page.body} linkTargets={doc.linkTargets} />
            </>
          ) : doc.group ? (
            <>
              <h2>{doc.group.title}</h2>
              {doc.group.operations.length === 0 ? (
                <p className="muted">这个分组里没有公开的操作。</p>
              ) : (
                <ul className="list">
                  {doc.group.operations.map((operation) => (
                    <li key={`${operation.method} ${operation.path}`} id={operation.anchor}>
                      <code>{operation.method}</code> {operation.path}
                      {operation.summary ? (
                        <div>{operation.summary}</div>
                      ) : null}
                      {operation.description ? (
                        <div className="muted">
                          <MarkdownView
                            source={operation.description}
                            linkTargets={doc.linkTargets}
                          />
                        </div>
                      ) : null}
                    </li>
                  ))}
                </ul>
              )}
            </>
          ) : (
            <p className="muted">没有这篇文档。</p>
          )}
        </article>
      </div>
    </main>
  );
}
