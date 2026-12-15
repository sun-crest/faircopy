"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type { DraftPage, ProjectDetail, VersionPages } from "@/lib/types";
import { canWrite, isAdmin } from "@/lib/types";
import { Missing } from "./missing";
import { SpecImportSection } from "./spec-import";

export function VersionScreen({
  projectId,
  versionId,
}: {
  projectId: string;
  versionId: string;
}) {
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [version, setVersion] = useState<VersionPages | null>(null);
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");

  useEffect(() => {
    Promise.all([
      api<ProjectDetail>(`/api/projects/${projectId}`),
      api<VersionPages>(`/api/projects/${projectId}/versions/${versionId}`),
    ])
      .then(([nextProject, nextVersion]) => {
        setProject(nextProject);
        setVersion(nextVersion);
      })
      .catch((caught: unknown) => {
        if (caught instanceof ApiError && caught.status === 401) {
          window.location.assign("/");
          return;
        }
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setError("没有打开版本");
      });
  }, [projectId, versionId]);

  if (missing) return <Missing />;
  if (!project || !version) return <main className="shell">{error || "正在打开…"}</main>;

  const writer = canWrite(project.role) && version.access === "draft";

  async function createPage(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setError("");
    try {
      const page = await api<DraftPage>(
        `/api/projects/${projectId}/versions/${versionId}/pages`,
        {
          method: "POST",
          body: JSON.stringify({
            title: form.get("title"),
            slug: form.get("slug"),
            body: form.get("body") ?? "",
          }),
        },
      );
      formElement.reset();
      setVersion((current) => (current ? { ...current, pages: [...current.pages, page] } : current));
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有建成页面");
    }
  }

  async function publish() {
    setError("");
    setNotice("");
    try {
      await api(`/api/projects/${projectId}/versions/${versionId}/publish`, { method: "POST" });
      setNotice("已发布这一版。latest 没有变。");
      setVersion((current) =>
        current
          ? {
              ...current,
              published: true,
              pages: current.pages.map((page) => ({ ...page, published: true })),
              groups: current.groups.map((group) => ({ ...group, published: true })),
            }
          : current,
      );
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有发布");
    }
  }

  async function unpublishGroup(nodeId: string) {
    setError("");
    setNotice("");
    try {
      await api(
        `/api/projects/${projectId}/versions/${versionId}/pages/${nodeId}/unpublish`,
        { method: "POST" },
      );
      setVersion((currentVersion) =>
        currentVersion
          ? {
              ...currentVersion,
              groups: currentVersion.groups.map((group) =>
                group.nodeId === nodeId ? { ...group, published: false } : group,
              ),
            }
          : currentVersion,
      );
      setNotice("已下线。草稿还在。");
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有下线");
    }
  }

  async function toggleVisibility(nodeId: string, current: string) {
    setError("");
    setNotice("");
    const next = current === "public" ? "internal" : "public";
    try {
      await api(
        `/api/projects/${projectId}/versions/${versionId}/pages/${nodeId}/visibility`,
        {
          method: "PUT",
          body: JSON.stringify({ visibility: next }),
        },
      );
      setVersion((currentVersion) =>
        currentVersion
          ? {
              ...currentVersion,
              groups: currentVersion.groups.map((group) =>
                group.nodeId === nodeId ? { ...group, visibility: next } : group,
              ),
            }
          : currentVersion,
      );
      setNotice("可见性已更新。门户下次读取就会按这个值过滤。");
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有改可见性");
    }
  }

  return (
    <main className="shell">
      <p>
        <Link href={`/projects/${projectId}`}>{project.displayName}</Link>
      </p>
      <h1>{version.label}</h1>
      <p className="muted">
        {version.published ? "这一版已经发布过。" : "这一版还没有发布。"}
        {version.latest ? " 它是 latest。" : " 它不是 latest。"}
        {writer ? " 你看到的是草稿。" : " 你看到的是已发布快照。"}
      </p>
      {writer ? (
        <>
          <form className="stack" onSubmit={createPage}>
            <label>
              标题
              <input name="title" type="text" required />
            </label>
            <label>
              路径
              <input name="slug" type="text" required placeholder="welcome" />
            </label>
            <label>
              正文
              <textarea name="body" rows={8} />
            </label>
            <button type="submit">新建页面</button>
          </form>
          <button type="button" onClick={publish}>
            发布这一版
          </button>
          <p className="muted">发布会把未删除的草稿写成这一版的快照，不改可见性，也不切换 latest。</p>
          <SpecImportSection projectId={projectId} versionId={versionId} />
        </>
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      {notice ? <p>{notice}</p> : null}
      <ul className="list">
        {version.pages.map((page) => (
          <li key={page.nodeId}>
            <Link href={`/projects/${projectId}/versions/${versionId}/pages/${page.nodeId}`}>
              {page.title}
              <span className="muted">
                {" "}
                · /{page.slug} · {page.visibility === "public" ? "公开" : "内部"}
                {page.published ? " · 已有快照" : " · 尚未发布"}
              </span>
            </Link>
          </li>
        ))}
      </ul>
      <h2>API 分组</h2>
      <ul className="list">
        {version.groups.map((group) => (
          <li key={group.nodeId} id={`group-${group.nodeId}`}>
            {group.title}
            <span className="muted">
              {" "}
              · /{group.slug} · {group.visibility === "public" ? "公开" : "内部"}
              {group.published ? " · 已有快照" : " · 尚未发布"}
            </span>
            {isAdmin(project.role) ? (
              <>
                <button type="button" onClick={() => toggleVisibility(group.nodeId, group.visibility)}>
                  {group.visibility === "public" ? "改为内部" : "改为公开"}
                </button>
                {group.published ? (
                  <button type="button" onClick={() => unpublishGroup(group.nodeId)}>
                    下线
                  </button>
                ) : null}
              </>
            ) : null}
          </li>
        ))}
      </ul>
    </main>
  );
}
