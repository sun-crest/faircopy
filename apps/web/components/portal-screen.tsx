"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type { PortalDocument } from "@/lib/types";
import { MarkdownView } from "./markdown-view";
import { Missing } from "./missing";

export function PortalScreen({ version, slug }: { version?: string; slug?: string }) {
  const [doc, setDoc] = useState<PortalDocument | null>(null);
  const [missing, setMissing] = useState(false);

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

  return (
    <main className="shell">
      <header
        className="portal-head"
        style={{ borderTopColor: doc.primaryColor ?? "#1c1917" }}
      >
        <h1>{doc.displayName}</h1>
        <nav className="row">
          {doc.versions.map((label) => (
            <Link key={label} href={`/v/${encodeURIComponent(label)}`}>
              {label}
              {label === doc.version ? " · 当前" : ""}
            </Link>
          ))}
        </nav>
      </header>
      <div className="layout">
        <nav>
          <ul className="list">
            {doc.pages.map((item) => (
              <li key={item.slug}>
                <Link href={`/v/${encodeURIComponent(doc.version)}/${encodeURIComponent(item.slug)}`}>
                  {item.title}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
        <article>
          <h2>{doc.page.title}</h2>
          <MarkdownView source={doc.page.body} />
        </article>
      </div>
    </main>
  );
}
