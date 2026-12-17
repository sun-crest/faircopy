"use client";

import dynamic from "next/dynamic";
import Link from "next/link";
import { FormEvent, useEffect, useRef, useState } from "react";
import type { ChangeEvent } from "react";
import { api, ApiError } from "@/lib/api";
import type {
  DraftPage,
  LinkTargets,
  ProjectDetail,
  UploadedAttachment,
  VersionPages,
} from "@/lib/types";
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
  const [linkTargets, setLinkTargets] = useState<LinkTargets>({ pages: {}, operations: {} });
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const [uploading, setUploading] = useState(false);
  const insertAtCursor = useRef<((text: string) => void) | null>(null);

  useEffect(() => {
    let live = true;
    api<LinkTargets>(`/api/projects/${projectId}/versions/${versionId}/link-targets`)
      .then((next) => {
        if (live) setLinkTargets(next);
      })
      .catch(() => {
        // 页面本身会按角色报错；这里保持空映射，相对链接显示为不可用。
      });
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
          let snapshot: DraftPage | null = null;
          try {
            const version = await api<VersionPages>(
              `/api/projects/${projectId}/versions/${versionId}`,
            );
            snapshot = version.pages.find((item) => item.nodeId === pageId) ?? null;
          } catch (versionError) {
            if (!live) return;
            if (versionError instanceof ApiError && versionError.status === 401) {
              window.location.assign("/");
              return;
            }
            if (!(versionError instanceof ApiError && versionError.status === 404)) {
              setError("没有打开页面");
              return;
            }
          }
          if (!snapshot) {
            // 草稿已删除但仍有快照：搜索结果可以打开对应的已发布页面。
            try {
              snapshot = await api<DraftPage>(
                `/api/projects/${projectId}/versions/${versionId}/published/${pageId}`,
              );
            } catch (snapshotError) {
              if (!live) return;
              if (snapshotError instanceof ApiError && snapshotError.status === 401) {
                window.location.assign("/");
                return;
              }
              if (!(snapshotError instanceof ApiError && snapshotError.status === 404)) {
                setError("没有打开页面");
                return;
              }
            }
          }
          if (!live) return;
          if (!snapshot) setMissing(true);
          else setPublished(snapshot);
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

  async function uploadAttachment(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setError("");
    setNotice("");
    setUploading(true);
    const form = new FormData();
    form.set("projectId", projectId);
    form.set("file", file);
    try {
      const uploaded = await api<UploadedAttachment>("/api/attachments", {
        method: "POST",
        body: form,
      });
      const label = markdownLabel(file.name || "附件");
      const image = file.type.startsWith("image/");
      const markdown = `${image ? "!" : ""}[${label}](/api/attachments/${uploaded.id})\n`;
      if (!insertAtCursor.current) {
        setError("编辑器还没有就绪，请稍后再试");
        return;
      }
      insertAtCursor.current(markdown);
      setNotice("附件已上传并插入正文。保存草稿后写入这一版。");
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "附件上传失败");
    } finally {
      setUploading(false);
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
        <MarkdownView source={published.body} linkTargets={linkTargets} />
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
        <MarkdownEditor
          initial={draft?.body ?? ""}
          onChange={setBody}
          onReady={(insert) => {
            insertAtCursor.current = insert;
          }}
        />
        <label>
          上传附件
          <input type="file" onChange={uploadAttachment} disabled={uploading} />
        </label>
        <p className="muted">图片插入为图片语法，其他文件插入为链接。</p>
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
      <MarkdownView source={body} linkTargets={linkTargets} />
    </main>
  );
}

function markdownLabel(name: string): string {
  const label = name
    .replace(/\\/g, "\\\\")
    .replace(/\[/g, "\\[")
    .replace(/\]/g, "\\]")
    .replace(/\r?\n/g, " ")
    .trim();
  return label || "附件";
}
