"use client";

import Link from "next/link";
import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type CSSProperties,
  type MouseEvent as ReactMouseEvent,
} from "react";
import { api } from "@/lib/api";
import type { PortalDocument } from "@/lib/types";
import { MarkdownView } from "./markdown-view";
import { Missing } from "./missing";
import { OperationDetailsPanel } from "./portal/operation-details";
import { PortalSearch, methodClass } from "./portal/portal-search";
import { VersionMenu } from "./portal/version-menu";
import { Icon } from "./ui/icon";
import { initialOf } from "./ui/identity";
import { ThemeSwitch } from "./ui/theme-switch";

type TocEntry = {
  id: string;
  text: string;
  level: number;
};

type NavItem = PortalDocument["nav"][number];

function versionHref(label: string): string {
  return `/v/${encodeURIComponent(label)}`;
}

function pageHref(version: string, slug: string): string {
  return `/v/${encodeURIComponent(version)}/${encodeURIComponent(slug)}`;
}

function readHash(): string {
  if (typeof window === "undefined") return "";
  const raw = window.location.hash.slice(1);
  try {
    return decodeURIComponent(raw);
  } catch {
    return raw;
  }
}

function uniqueHeadingId(
  text: string,
  index: number,
  used: Set<string>,
): string {
  const base = text
    .toLowerCase()
    .trim()
    .replace(/\s+/g, "-")
    .replace(/[^\p{L}\p{N}_-]/gu, "")
    .replace(/-+/g, "-")
    .replace(/^-+|-+$/g, "");
  const original = base || `section-${index + 1}`;
  let id = original;
  let suffix = 2;
  while (used.has(id)) {
    id = `${original}-${suffix}`;
    suffix += 1;
  }
  used.add(id);
  return id;
}

export function PortalScreen({
  version,
  slug,
}: {
  version?: string;
  slug?: string;
}) {
  const [doc, setDoc] = useState<PortalDocument | null>(null);
  const [missing, setMissing] = useState(false);
  const [navOpen, setNavOpen] = useState(false);
  const [searchOpen, setSearchOpen] = useState(false);
  const [groupOpen, setGroupOpen] = useState(true);
  const [openOperations, setOpenOperations] = useState<Set<string>>(
    () => new Set(),
  );
  const [guideToc, setGuideToc] = useState<TocEntry[]>([]);
  const [activeTocId, setActiveTocId] = useState<string | null>(null);
  const sidebarRef = useRef<HTMLElement>(null);
  const menuButtonRef = useRef<HTMLButtonElement>(null);
  const closeNav = useCallback(() => setNavOpen(false), []);
  const closeNavAndReturnFocus = useCallback(() => {
    setNavOpen(false);
    menuButtonRef.current?.focus();
  }, []);

  useEffect(() => {
    let live = true;
    setMissing(false);
    setDoc(null);
    setSearchOpen(false);
    setNavOpen(false);
    setGroupOpen(true);
    setOpenOperations(new Set());
    setGuideToc([]);
    setActiveTocId(null);

    const params = new URLSearchParams();
    if (version) params.set("version", version);
    const query = params.size > 0 ? `?${params.toString()}` : "";
    const path = slug
      ? `/api/portal/pages/${encodeURIComponent(slug)}${query}`
      : `/api/portal${query}`;
    api<PortalDocument>(path)
      .then((next) => {
        if (live) setDoc(next);
      })
      .catch(() => {
        if (!live) return;
        setDoc(null);
        setMissing(true);
      });
    return () => {
      live = false;
    };
  }, [version, slug]);

  useEffect(() => {
    if (!doc) return;
    const current = doc.page?.title ?? doc.group?.title;
    const previous = document.title;
    document.title = current
      ? `${current} · ${doc.displayName}`
      : doc.displayName;
    return () => {
      document.title = previous;
    };
  }, [doc]);

  useEffect(() => {
    if (navOpen) document.body.classList.add("portal-nav-open");
    else document.body.classList.remove("portal-nav-open");
    return () => {
      document.body.classList.remove("portal-nav-open");
    };
  }, [navOpen]);

  useEffect(() => {
    if (!navOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") closeNavAndReturnFocus();
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [navOpen, closeNavAndReturnFocus]);

  useEffect(() => {
    if (!navOpen) return;
    const first = sidebarRef.current?.querySelector<HTMLElement>(
      "a, button",
    );
    first?.focus();
  }, [navOpen]);

  useEffect(() => {
    if (!doc) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (
        (event.metaKey || event.ctrlKey) &&
        event.key.toLowerCase() === "k"
      ) {
        event.preventDefault();
        setSearchOpen(true);
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [doc]);

  useEffect(() => {
    const group = doc?.group;
    if (!group) {
      setOpenOperations(new Set());
      return;
    }
    const anchors = new Set(
      group.operations.map((operation) => operation.anchor),
    );
    const hash = readHash();
    const next = new Set<string>();
    if (hash && anchors.has(hash)) {
      next.add(hash);
      setActiveTocId(hash);
      requestAnimationFrame(() => {
        document.getElementById(hash)?.scrollIntoView({ block: "start" });
      });
    } else {
      if (group.operations[0]) next.add(group.operations[0].anchor);
      setActiveTocId(null);
    }
    setOpenOperations(next);
  }, [doc?.group]);

  useEffect(() => {
    const group = doc?.group;
    if (!group) return;
    const anchors = new Set(
      group.operations.map((operation) => operation.anchor),
    );
    const handleHashChange = () => {
      const hash = readHash();
      if (!hash || !anchors.has(hash)) return;
      setOpenOperations((current) => {
        if (current.has(hash)) return current;
        const next = new Set(current);
        next.add(hash);
        return next;
      });
      setActiveTocId(hash);
      requestAnimationFrame(() => {
        document.getElementById(hash)?.scrollIntoView({ block: "start" });
      });
    };
    window.addEventListener("hashchange", handleHashChange);
    return () => window.removeEventListener("hashchange", handleHashChange);
  }, [doc?.group]);

  const openAnchor = useCallback((anchor: string, scroll: boolean) => {
    setOpenOperations((current) => {
      if (current.has(anchor)) return current;
      const next = new Set(current);
      next.add(anchor);
      return next;
    });
    setActiveTocId(anchor);
    if (scroll) {
      requestAnimationFrame(() => {
        document.getElementById(anchor)?.scrollIntoView({ block: "start" });
      });
    }
  }, []);

  const goToAnchor = useCallback(
    (event: ReactMouseEvent<HTMLAnchorElement>, anchor: string) => {
      event.preventDefault();
      openAnchor(anchor, true);
      try {
        const { pathname, search } = window.location;
        window.history.replaceState(
          null,
          "",
          `${pathname}${search}#${anchor}`,
        );
      } catch {
        /* 受限环境忽略地址更新 */
      }
    },
    [openAnchor],
  );

  const handlePortalNavigate = useCallback(
    (url: string) => {
      if (typeof window === "undefined") return;
      let parsed: URL;
      try {
        parsed = new URL(url, window.location.origin);
      } catch {
        return;
      }
      if (parsed.origin !== window.location.origin) return;
      if (parsed.pathname !== window.location.pathname) return;
      let anchor = parsed.hash.slice(1);
      try {
        anchor = decodeURIComponent(anchor);
      } catch {
        /* 保留原片段 */
      }
      if (!anchor) return;
      if (
        doc?.group?.operations.some((operation) => operation.anchor === anchor)
      ) {
        openAnchor(anchor, true);
      }
    },
    [doc?.group, openAnchor],
  );

  const handleGuideRendered = useCallback((container: HTMLDivElement) => {
    const headings = Array.from(
      container.querySelectorAll<HTMLElement>("h2, h3"),
    );
    const used = new Set<string>();
    const entries: TocEntry[] = [];
    headings.forEach((heading, index) => {
      const text = heading.textContent?.trim() ?? "";
      if (!text) return;
      const id = uniqueHeadingId(text, index, used);
      heading.id = id;
      entries.push({
        id,
        text,
        level: heading.tagName === "H3" ? 3 : 2,
      });
    });
    setGuideToc(entries);
  }, []);

  useEffect(() => {
    if (!doc?.page || guideToc.length === 0) return;
    const hash = readHash();
    if (!hash) return;
    if (!guideToc.some((entry) => entry.id === hash)) return;
    setActiveTocId(hash);
    requestAnimationFrame(() => {
      document.getElementById(hash)?.scrollIntoView({ block: "start" });
    });
  }, [doc?.page, guideToc]);

  useEffect(() => {
    if (!doc?.page || guideToc.length === 0) return;
    if (typeof IntersectionObserver === "undefined") return;
    const headings = guideToc
      .map((entry) => document.getElementById(entry.id))
      .filter((element): element is HTMLElement => element !== null);
    if (headings.length === 0) return;
    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((entry) => entry.isIntersecting)
          .sort(
            (a, b) => a.boundingClientRect.top - b.boundingClientRect.top,
          );
        if (visible[0]) setActiveTocId(visible[0].target.id);
      },
      { rootMargin: "-90px 0px -70% 0px", threshold: 0 },
    );
    headings.forEach((heading) => observer.observe(heading));
    return () => observer.disconnect();
  }, [doc?.page, guideToc]);

  if (missing) return <Missing />;
  if (!doc) {
    return (
      <main className="page" id="main">
        <p className="muted">正在打开…</p>
      </main>
    );
  }

  const isPageNav = (item: NavItem) =>
    doc.page?.slug === item.slug ||
    Object.prototype.hasOwnProperty.call(doc.linkTargets.pages, item.slug);
  const pageNav = doc.nav.filter(isPageNav);
  const groupNav = doc.nav.filter((item) => !isPageNav(item));
  const guideHref = pageNav[0]
    ? pageHref(doc.version, pageNav[0].slug)
    : versionHref(doc.version);
  const apiHref = groupNav[0]
    ? pageHref(doc.version, groupNav[0].slug)
    : versionHref(doc.version);
  const currentSlug = doc.page?.slug ?? doc.group?.slug ?? "";
  const navIndex = doc.nav.findIndex((item) => item.slug === currentSlug);
  const previousNav = navIndex > 0 ? doc.nav[navIndex - 1] : null;
  const nextNav =
    navIndex >= 0 && navIndex < doc.nav.length - 1
      ? doc.nav[navIndex + 1]
      : null;

  const portalStyle = doc.primaryColor
    ? ({
        "--portal-primary": doc.primaryColor,
        "--portal-primary-soft": `color-mix(in srgb, ${doc.primaryColor} 12%, var(--portal-bg))`,
      } as CSSProperties)
    : undefined;
  const portalInitial = initialOf(doc.displayName, "门");
  const groupAnchor = doc.group ? `group-${doc.group.slug}` : "";
  const groupToc: TocEntry[] = doc.group
    ? [
        { id: groupAnchor, text: doc.group.title, level: 2 },
        ...doc.group.operations.map((operation) => ({
          id: operation.anchor,
          text:
            operation.summary?.trim() ||
            `${operation.method} ${operation.path}`,
          level: 3,
        })),
      ]
    : [];
  const tocEntries = doc.page ? guideToc : groupToc;

  function handleTocClick(
    event: ReactMouseEvent<HTMLAnchorElement>,
    entry: TocEntry,
  ) {
    setActiveTocId(entry.id);
    if (
      doc?.group?.operations.some(
        (operation) => operation.anchor === entry.id,
      )
    ) {
      goToAnchor(event, entry.id);
    }
  }

  const pager =
    previousNav || nextNav ? (
      <nav className="pager" aria-label="文档翻页">
        {previousNav ? (
          <Link
            href={pageHref(doc.version, previousNav.slug)}
            onClick={closeNav}
          >
            <span className="dir">
              <Icon name="i-arrow-left" size="sm" /> 上一篇
            </span>
            <span className="name">{previousNav.title}</span>
          </Link>
        ) : (
          <span />
        )}
        {nextNav ? (
          <Link
            className="next"
            href={pageHref(doc.version, nextNav.slug)}
            onClick={closeNav}
          >
            <span className="dir">
              下一篇 <Icon name="i-arrow-right" size="sm" />
            </span>
            <span className="name">{nextNav.title}</span>
          </Link>
        ) : (
          <span />
        )}
      </nav>
    ) : null;

  return (
    <>
      <a className="skip-link" href="#portal-main">
        跳到正文
      </a>
      <div className="portal" style={portalStyle}>
        <header className="portal-header">
          <div className="portal-header-inner">
            <button
              ref={menuButtonRef}
              className="btn btn-icon portal-menu-btn"
              type="button"
              aria-label={navOpen ? "关闭文档导航" : "打开文档导航"}
              aria-expanded={navOpen}
              aria-controls="portal-sidebar"
              onClick={() => {
                if (navOpen) closeNav();
                else setNavOpen(true);
              }}
            >
              <Icon name={navOpen ? "i-x" : "i-menu"} />
            </button>
            <Link className="portal-brand" href={versionHref(doc.version)}>
              {doc.logoUrl ? (
                <img
                  className="portal-logo"
                  src={doc.logoUrl}
                  alt={`${doc.displayName} Logo`}
                  style={{ display: "block", objectFit: "cover" }}
                />
              ) : (
                <span className="portal-logo" aria-hidden="true">
                  {portalInitial}
                </span>
              )}
              <span className="portal-brand-name">{doc.displayName}</span>
            </Link>
            <nav className="portal-topnav" aria-label="主导航">
              <Link
                href={guideHref}
                className={doc.page ? "active" : undefined}
                aria-current={doc.page ? "page" : undefined}
              >
                指南
              </Link>
              <Link
                href={apiHref}
                className={doc.group ? "active" : undefined}
                aria-current={doc.group ? "page" : undefined}
              >
                API 参考
              </Link>
            </nav>
            <div className="portal-header-spacer" />
            <div className="portal-header-actions">
              <VersionMenu current={doc.version} versions={doc.versions} />
              <button
                className="portal-search-trigger"
                type="button"
                aria-label="搜索文档"
                onClick={() => setSearchOpen(true)}
              >
                <Icon name="i-search" size="sm" />
                <span className="search-text">搜索文档</span>
                <span className="kbd">⌘K</span>
              </button>
              <ThemeSwitch compact />
            </div>
          </div>
        </header>

        <div className="portal-layout">
          <aside
            ref={sidebarRef}
            className="portal-sidebar"
            id="portal-sidebar"
            aria-label="文档导航"
          >
            {pageNav.length > 0 ? (
              <div className="portal-nav-section">
                <div className="portal-nav-label">指南</div>
                <nav className="portal-nav">
                  {pageNav.map((item) => {
                    const active = doc.page?.slug === item.slug;
                    return (
                      <Link
                        key={item.slug}
                        href={pageHref(doc.version, item.slug)}
                        className={active ? "active" : undefined}
                        aria-current={active ? "page" : undefined}
                        onClick={closeNav}
                      >
                        <Icon name="i-file" />
                        {item.title}
                      </Link>
                    );
                  })}
                </nav>
              </div>
            ) : null}
            {groupNav.length > 0 ? (
              <div className="portal-nav-section">
                <div className="portal-nav-label">API 参考</div>
                <nav className="portal-nav">
                  {groupNav.map((item) => {
                    const currentGroup =
                      doc.group && doc.group.slug === item.slug
                        ? doc.group
                        : null;
                    if (currentGroup) {
                      const operations = currentGroup.operations;
                      return (
                        <div
                          key={item.slug}
                          className={`portal-nav-group${
                            groupOpen ? " open" : ""
                          }`}
                        >
                          <div className="portal-nav-group-head">
                            <Link
                              href={pageHref(doc.version, item.slug)}
                              className="active"
                              aria-current="page"
                              onClick={closeNav}
                            >
                              <Icon name="i-braces" />
                              {item.title}
                            </Link>
                            {operations.length > 0 ? (
                              <button
                                className="portal-nav-toggle"
                                type="button"
                                aria-label={`收起或展开 ${item.title}`}
                                aria-expanded={groupOpen}
                                onClick={() =>
                                  setGroupOpen((value) => !value)
                                }
                              >
                                <Icon name="i-chevron-right" />
                              </button>
                            ) : null}
                          </div>
                          {operations.length > 0 ? (
                            <div className="portal-nav-sub">
                              {operations.map((operation) => (
                                <a
                                  key={operation.anchor}
                                  href={`#${operation.anchor}`}
                                  onClick={(event) => {
                                    closeNav();
                                    goToAnchor(event, operation.anchor);
                                  }}
                                >
                                  <span className="m">
                                    {operation.method}
                                  </span>
                                  {operation.summary?.trim() ||
                                    operation.path}
                                </a>
                              ))}
                            </div>
                          ) : null}
                        </div>
                      );
                    }
                    return (
                      <div key={item.slug} className="portal-nav-group">
                        <div className="portal-nav-group-head">
                          <Link
                            href={pageHref(doc.version, item.slug)}
                            onClick={closeNav}
                          >
                            <Icon name="i-braces" />
                            {item.title}
                          </Link>
                        </div>
                      </div>
                    );
                  })}
                </nav>
              </div>
            ) : null}
          </aside>
          <div
            className="portal-sidebar-scrim"
            onClick={closeNavAndReturnFocus}
            aria-hidden="true"
          />

          <main className="portal-main" id="portal-main">
            <div className="portal-breadcrumb">
              {doc.page ? (
                <>
                  <Link href={guideHref}>指南</Link>
                  <span className="sep">/</span>
                  <span>{doc.page.title}</span>
                </>
              ) : doc.group ? (
                <>
                  <Link href={apiHref}>API 参考</Link>
                  <span className="sep">/</span>
                  <span>{doc.group.title}</span>
                </>
              ) : null}
            </div>

            {doc.page ? (
              <article className="portal-article">
                <h1 className="portal-title">{doc.page.title}</h1>
                <p className="portal-lead">
                  {doc.displayName} · 版本 {doc.version} 的公开指南。
                </p>
                <div className="portal-meta">
                  <span className="tag">指南</span>
                  <span>版本 {doc.version}</span>
                  <span className="sep">·</span>
                  <span>/{doc.page.slug}</span>
                </div>
                {doc.page.body.trim() ? (
                  <MarkdownView
                    source={doc.page.body}
                    linkTargets={doc.linkTargets}
                    onRendered={handleGuideRendered}
                  />
                ) : (
                  <p className="muted" style={{ marginTop: 28 }}>
                    这篇文档还没有正文。
                  </p>
                )}
                {pager}
              </article>
            ) : doc.group ? (
              <article className="portal-article api-intro">
                <h1 className="portal-title">API 参考</h1>
                <p className="portal-lead">
                  {doc.displayName} · 版本 {doc.version} 的公开 API 分组「
                  {doc.group.title}」，共 {doc.group.operations.length}{" "}
                  个操作。
                </p>
                <div className="portal-meta">
                  <span className="tag">API 分组</span>
                  <span>{doc.group.operations.length} 个公开操作</span>
                  <span className="sep">·</span>
                  <span>版本 {doc.version}</span>
                  <span className="sep">·</span>
                  <span>/{doc.group.slug}</span>
                </div>
                <h2 className="portal-section-title" id={groupAnchor}>
                  {doc.group.title}
                </h2>
                {doc.group.operations.length === 0 ? (
                  <p className="muted">这个分组里没有公开的操作。</p>
                ) : (
                  doc.group.operations.map((operation) => {
                    const open = openOperations.has(operation.anchor);
                    return (
                      <section
                        key={operation.anchor}
                        className={`endpoint${open ? " open" : ""}`}
                        id={operation.anchor}
                      >
                        <button
                          className="endpoint-head"
                          type="button"
                          aria-expanded={open}
                          onClick={() =>
                            setOpenOperations((current) => {
                              const next = new Set(current);
                              if (next.has(operation.anchor)) {
                                next.delete(operation.anchor);
                              } else {
                                next.add(operation.anchor);
                              }
                              return next;
                            })
                          }
                        >
                          <span
                            className={`method ${methodClass(
                              operation.method,
                            )}`}
                          >
                            {operation.method}
                          </span>
                          <span className="endpoint-path">
                            {operation.path}
                          </span>
                          <span className="endpoint-summary">
                            {operation.summary ?? ""}
                          </span>
                          <span className="endpoint-chevron">
                            <Icon name="i-chevron-down" />
                          </span>
                        </button>
                        <div className="endpoint-body">
                          {operation.description?.trim() ? (
                            <div className="endpoint-desc">
                              <MarkdownView
                                source={operation.description}
                                linkTargets={doc.linkTargets}
                              />
                            </div>
                          ) : (
                            <p className="endpoint-desc muted">
                              这个操作没有公开说明。
                            </p>
                          )}
                          <OperationDetailsPanel
                            operation={operation}
                            linkTargets={doc.linkTargets}
                          />
                        </div>
                      </section>
                    );
                  })
                )}
                {pager}
              </article>
            ) : (
              <p className="muted">没有这篇文档。</p>
            )}
          </main>

          <aside className="portal-toc" aria-label="本页目录">
            <div className="toc-title">本页目录</div>
            <nav className="toc-list">
              {tocEntries.map((entry) => (
                <a
                  key={entry.id}
                  href={`#${entry.id}`}
                  className={
                    [
                      entry.level >= 3 ? "sub" : null,
                      entry.id === activeTocId ? "active" : null,
                    ]
                      .filter(Boolean)
                      .join(" ") || undefined
                  }
                  onClick={(event) => handleTocClick(event, entry)}
                >
                  {entry.text}
                </a>
              ))}
            </nav>
          </aside>
        </div>

        <footer className="portal-footer">
          <div className="left">
            <span className="brand-dot" aria-hidden="true">
              {portalInitial}
            </span>
            <span>{doc.displayName}</span>
          </div>
          <div style={{ display: "flex", gap: 16, flexWrap: "wrap" }}>
            <span>版本 {doc.version}</span>
            <span>由 Faircopy 提供文档托管</span>
          </div>
        </footer>
      </div>

      <PortalSearch
        open={searchOpen}
        onClose={() => setSearchOpen(false)}
        version={doc.version}
        displayName={doc.displayName}
        onNavigate={handlePortalNavigate}
      />
    </>
  );
}