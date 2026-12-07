"use client";

import dynamic from "next/dynamic";
import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type { DraftPage, ProjectDetail, VersionPages } from "@/lib/types";
import { isAdmin } from "@/lib/types";
import { MarkdownView } from "./markdown-view";
import { Missing } from "./missing";

const MarkdownEditor = dynamic(
  () => import("./markdown-editor").then((mod) => mod.MarkdownEditor),
  { ssr: false },
);

export function PageScreen({
  projectId,
  versionId,
  pageId,
}: {
  projectId: string;
  versionId: string;
  pageId: string;
}) {
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [draft, setDraft] = useState<DraftPage | null>(null);
  const [published, setPublished] = useState<DraftPage | null>(null);
  const [title, setTitle] = useState("");
  const [slug, setSlug] = useState("");
  const [body, setBody] = useState("");
  const [visibility, setVisibility] = useState("internal");
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    let live = true;
    api<ProjectDetail>(`/api/projects/${projectId}`)
      .then(async (nextProject) => {
        if (!live) return;
        setProject(nextProject);
        try {
          const page = await api<DraftPage>(
            `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}`,
          );
          if (!live) return;
          setDraft(page);
          setTitle(page.title);
          setSlug(page.slug);
          setBody(page.body);
          setVisibility(page.visibility);
        } catch (caught) {
          if (!(caught instanceof ApiError) || caught.status !== 404) {
            if (live) setError("没有打开页面");
            return;
          }
          const version = await api<VersionPages>(
            `/api/projects/${projectId}/versions/${versionId}`,
          );
          const page = version.pages.find((item) => item.nodeId === pageId) ?? null;
          if (!live) return;
          if (!page) setMissing(true);
          else setPublished(page);
        }
      })
      .catch((caught: unknown) => {
        if (caught instanceof ApiError && caught.status === 401) {
          window.location.assign("/");
          return;
        }
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setError("没有打开页面");
      });
    return () => {
      live = false;
    };
  }, [projectId, versionId, pageId]);

  if (missing) return <Missing />;
  if (!project || (!draft && !published)) {
    return <main className="shell">{error || "正在打开…"}</main>;
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    try {
      const page = await api<DraftPage>(
        `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}`,
        {
          method: "PUT",
          body: JSON.stringify({ title, slug, body }),
        },
      );
      setDraft(page);
      setNotice("草稿已保存。已发布快照没有变。");
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有保存");
    }
  }

  async function saveVisibility(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    setNotice("");
    try {
      await api(
        `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}/visibility`,
        {
          method: "PUT",
          body: JSON.stringify({ visibility }),
        },
      );
      setDraft((current) => (current ? { ...current, visibility } : current));
      setNotice("可见性已更新。门户下次读取就会按这个值过滤。");
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有改可见性");
    }
  }

  async function unpublish() {
    setError("");
    setNotice("");
    try {
      await api(
        `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}/unpublish`,
        { method: "POST" },
      );
      setDraft((current) => (current ? { ...current, published: false } : current));
      setNotice("已下线。草稿还在。");
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有下线");
    }
  }

  if (published) {
    return (
      <main className="shell">
        <p>
          <Link href={`/projects/${projectId}/versions/${versionId}`}>返回版本</Link>
        </p>
        <h1>{published.title}</h1>
        <p className="muted">作者 {published.authorName}</p>
        <MarkdownView source={published.body} />
      </main>
    );
  }

  return (
    <main className="shell">
      <p>
        <Link href={`/projects/${projectId}/versions/${versionId}`}>返回版本</Link>
      </p>
      <h1>编辑草稿</h1>
      <p className="muted">作者 {draft?.authorName}</p>
      <form className="stack" onSubmit={save}>
        <label>
          标题
          <input value={title} onChange={(event) => setTitle(event.target.value)} required />
        </label>
        <label>
          路径
          <input value={slug} onChange={(event) => setSlug(event.target.value)} required />
        </label>
        <MarkdownEditor initial={draft?.body ?? ""} onChange={setBody} />
        <button type="submit">保存草稿</button>
      </form>
      {isAdmin(project.role) ? (
        <form className="row" onSubmit={saveVisibility}>
          <label>
            可见性
            <select value={visibility} onChange={(event) => setVisibility(event.target.value)}>
              <option value="internal">内部</option>
              <option value="public">公开</option>
            </select>
          </label>
          <button type="submit">保存可见性</button>
          {draft?.published ? (
            <button type="button" onClick={unpublish}>
              下线
            </button>
          ) : null}
        </form>
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      {notice ? <p>{notice}</p> : null}
      <h2>预览</h2>
      <MarkdownView source={body} />
    </main>
  );
}
