"use client";

import dynamic from "next/dynamic";
import Link from "next/link";
import { useEffect, useRef, useState, type ChangeEvent } from "react";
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
import type { MarkdownInsert } from "./markdown-editor";
import { Missing } from "./missing";
import { Badge } from "./ui/badge";
import { Button } from "./ui/button";
import { Icon } from "./ui/icon";
import { ThemeSwitch } from "./ui/theme-switch";
import { useToast } from "./ui/toast";

const MarkdownEditor = dynamic(
  () => import("./markdown-editor").then((mod) => mod.MarkdownEditor),
  { ssr: false },
);

function VisibilityBadge({ visibility }: { visibility: string }) {
  const isPublic = visibility === "public";
  return (
    <Badge variant={isPublic ? "public" : "internal"}>
      <Icon name={isPublic ? "i-globe" : "i-lock"} />
      {isPublic ? "公开" : "内部"}
    </Badge>
  );
}

export function PageScreen({
  projectId,
  versionId,
  pageId,
}: {
  projectId: string;
  versionId: string;
  pageId: string;
}) {
  const { toast } = useToast();
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [draft, setDraft] = useState<DraftPage | null>(null);
  const [published, setPublished] = useState<DraftPage | null>(null);
  const [title, setTitle] = useState("");
  const [slug, setSlug] = useState("");
  const [body, setBody] = useState("");
  const [initialBody, setInitialBody] = useState("");
  const [savedValues, setSavedValues] = useState({
    title: "",
    slug: "",
    body: "",
  });
  const [visibility, setVisibility] = useState("internal");
  const [linkTargets, setLinkTargets] = useState<LinkTargets>({
    pages: {},
    operations: {},
  });
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [visibilityBusy, setVisibilityBusy] = useState(false);
  const [unpublishing, setUnpublishing] = useState(false);
  const [showPreview, setShowPreview] = useState(false);
  const insertAtCursor = useRef<MarkdownInsert | null>(null);
  const attachmentInput = useRef<HTMLInputElement>(null);
  const titleInput = useRef<HTMLInputElement>(null);
  const slugInput = useRef<HTMLInputElement>(null);

  useEffect(() => {
    let live = true;
    setProject(null);
    setDraft(null);
    setPublished(null);
    setMissing(false);
    setError("");
    setShowPreview(false);
    setInitialBody("");
    setLinkTargets({ pages: {}, operations: {} });

    api<LinkTargets>(
      `/api/projects/${projectId}/versions/${versionId}/link-targets`,
    )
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
          setInitialBody(page.body);
          setSavedValues({
            title: page.title,
            slug: page.slug,
            body: page.body,
          });
          setVisibility(page.visibility);
        } catch (caught) {
          if (!live) return;
          if (caught instanceof ApiError && caught.status === 401) {
            window.location.assign("/");
            return;
          }
          if (!(caught instanceof ApiError) || caught.status !== 404) {
            setError("没有打开页面");
            return;
          }
          let snapshot: DraftPage | null = null;
          try {
            const version = await api<VersionPages>(
              `/api/projects/${projectId}/versions/${versionId}`,
            );
            if (!live) return;
            snapshot =
              version.pages.find((item) => item.nodeId === pageId) ?? null;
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
              if (
                snapshotError instanceof ApiError &&
                snapshotError.status === 401
              ) {
                window.location.assign("/");
                return;
              }
              if (
                !(
                  snapshotError instanceof ApiError &&
                  snapshotError.status === 404
                )
              ) {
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
        if (!live) return;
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
    return (
      <main className="page" id="main">
        {error ? (
          <div className="banner banner-warn" role="alert">
            <Icon name="i-alert" />
            <div className="grow">{error}</div>
          </div>
        ) : (
          <p className="muted">正在打开…</p>
        )}
      </main>
    );
  }

  const versionLabel =
    project.versions.find((item) => item.id === versionId)?.label ?? "";
  const admin = isAdmin(project.role);
  const dirty =
    draft !== null &&
    (title !== savedValues.title ||
      slug !== savedValues.slug ||
      body !== savedValues.body);
  const lineCount = body.split("\n").length;

  async function saveDraft() {
    if (!draft) return;
    setError("");
    if (!title.trim()) {
      toast("请填写页面标题。", { warn: true });
      titleInput.current?.focus();
      return;
    }
    if (!slug.trim()) {
      toast("请填写页面路径。", { warn: true });
      slugInput.current?.focus();
      return;
    }
    setSaving(true);
    try {
      const page = await api<DraftPage>(
        `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}`,
        {
          method: "PUT",
          body: JSON.stringify({ title, slug, body }),
        },
      );
      setDraft(page);
      setTitle(page.title);
      setSlug(page.slug);
      setBody(page.body);
      setSavedValues({
        title: page.title,
        slug: page.slug,
        body: page.body,
      });
      toast("草稿已保存。已发布快照没有变。");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        window.location.assign("/");
        return;
      }
      toast(
        caught instanceof ApiError && caught.message ? caught.message : "没有保存",
        { warn: true },
      );
    } finally {
      setSaving(false);
    }
  }

  async function uploadAttachments(files: File[]) {
    if (files.length === 0) return;
    setError("");
    setUploading(true);
    try {
      for (const file of files) {
        const form = new FormData();
        form.set("projectId", projectId);
        form.set("file", file);
        const uploaded = await api<UploadedAttachment>("/api/attachments", {
          method: "POST",
          body: form,
        });
        const label = markdownLabel(file.name || "附件");
        const image = file.type.startsWith("image/");
        const markdown = `${image ? "!" : ""}[${label}](/api/attachments/${uploaded.id})\n`;
        if (!insertAtCursor.current) {
          toast("编辑器还没有就绪，请稍后再试", { warn: true });
          return;
        }
        insertAtCursor.current(markdown);
      }
      toast("附件已上传并插入正文。保存草稿后写入这一版。");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        window.location.assign("/");
        return;
      }
      toast(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "附件上传失败",
        { warn: true },
      );
    } finally {
      setUploading(false);
    }
  }

  function handleAttachmentInput(event: ChangeEvent<HTMLInputElement>) {
    const files = event.target.files ? Array.from(event.target.files) : [];
    event.target.value = "";
    if (files.length > 0) void uploadAttachments(files);
  }

  async function updateVisibility(next: string) {
    const previous = visibility;
    setVisibility(next);
    setVisibilityBusy(true);
    try {
      await api(
        `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}/visibility`,
        {
          method: "PUT",
          body: JSON.stringify({ visibility: next }),
        },
      );
      setDraft((current) =>
        current ? { ...current, visibility: next } : current,
      );
      toast("可见性已更新。门户下次读取就会按这个值过滤。");
    } catch (caught) {
      setVisibility(previous);
      if (caught instanceof ApiError && caught.status === 401) {
        window.location.assign("/");
        return;
      }
      toast(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有改可见性",
        { warn: true },
      );
    } finally {
      setVisibilityBusy(false);
    }
  }

  async function unpublish() {
    setUnpublishing(true);
    try {
      await api(
        `/api/projects/${projectId}/versions/${versionId}/pages/${pageId}/unpublish`,
        { method: "POST" },
      );
      setDraft((current) =>
        current ? { ...current, published: false } : current,
      );
      toast("已下线。草稿还在。");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        window.location.assign("/");
        return;
      }
      toast(
        caught instanceof ApiError && caught.message ? caught.message : "没有下线",
        { warn: true },
      );
    } finally {
      setUnpublishing(false);
    }
  }

  function insertSnippet(text: string, mode: "inline" | "block" = "inline") {
    if (!insertAtCursor.current) {
      toast("编辑器还没有就绪，请稍后再试", { warn: true });
      return;
    }
    insertAtCursor.current(text, mode);
  }

  if (published) {
    return (
      <div className="editor-app">
        <a className="skip-link" href="#snapshot-content">
          跳到正文
        </a>
        <header className="editor-top">
          <Link
            className="editor-back"
            href={`/projects/${projectId}/versions/${versionId}`}
          >
            <Icon name="i-arrow-left" size="sm" />
            <span className="hide-sm">返回</span> {versionLabel || "版本"}
          </Link>
          <span className="sep" style={{ color: "var(--line-strong)" }}>
            /
          </span>
          <nav className="editor-crumb" aria-label="面包屑">
            <span className="hide-sm">{project.displayName}</span>
            <span className="sep hide-sm">/</span>
            <span className="doc-name">{published.title}</span>
          </nav>
          <span className="editor-state saved">
            <span className="status-dot" />
            <span className="hide-sm">只读快照</span>
          </span>
          <div className="editor-actions">
            <ThemeSwitch compact />
          </div>
        </header>

        <div className="editor-meta">
          <div className="meta-slug">
            <span className="prefix">
              {versionLabel ? `/${versionLabel}/` : "/"}
            </span>
            <span
              className="mono"
              style={{ color: "var(--ink-soft)", padding: "0 6px" }}
            >
              {published.slug}
            </span>
          </div>
          <VisibilityBadge visibility={published.visibility} />
          <Badge variant="published">已发布快照</Badge>
          <span className="meta-spacer" />
          <span>作者 {published.authorName || "—"}</span>
          <span>·</span>
          <span>只读视图</span>
        </div>

        <section
          className="preview-pane editor-readonly"
          id="snapshot-content"
          tabIndex={-1}
          aria-label="已发布快照"
        >
          <div className="pane-head preview-head">
            <div
              style={{ display: "flex", alignItems: "center", gap: 10 }}
            >
              <span className="pane-title">已发布快照</span>
              <span className="preview-label">
                <Icon name="i-globe" size="sm" />
                公开门户样式{versionLabel ? ` · ${versionLabel}` : ""}
              </span>
            </div>
            <VisibilityBadge visibility={published.visibility} />
          </div>
          <div className="preview-inner">
            <article className="preview-doc">
              {published.body.trim() ? (
                <MarkdownView
                  source={published.body}
                  linkTargets={linkTargets}
                />
              ) : (
                <p className="muted">这一页没有正文。</p>
              )}
            </article>
          </div>
        </section>
      </div>
    );
  }

  if (!draft) {
    return (
      <main className="page" id="main">
        <p className="muted">正在打开…</p>
      </main>
    );
  }

  return (
    <div className="editor-app">
      <a className="skip-link" href="#markdown-editor">
        跳到编辑器
      </a>
      <header className="editor-top">
        <Link
          className="editor-back"
          href={`/projects/${projectId}/versions/${versionId}`}
        >
          <Icon name="i-arrow-left" size="sm" />
          <span className="hide-sm">返回</span> {versionLabel || "版本"}
        </Link>
        <span className="sep" style={{ color: "var(--line-strong)" }}>
          /
        </span>
        <nav className="editor-crumb" aria-label="面包屑">
          <span className="hide-sm">{project.displayName}</span>
          <span className="sep hide-sm">/</span>
          <span className="doc-name">{title || draft.title || "未命名页面"}</span>
        </nav>
        <span className={dirty ? "editor-state" : "editor-state saved"}>
          <span className="status-dot" />
          <span className="hide-sm">
            {saving ? "正在保存…" : dirty ? "草稿有改动" : "草稿已保存"}
          </span>
        </span>
        <div className="editor-actions">
          <Button
            size="sm"
            className="only-narrow"
            aria-label={showPreview ? "切换到编辑" : "切换到预览"}
            aria-pressed={showPreview}
            onClick={() => setShowPreview((current) => !current)}
          >
            <Icon name={showPreview ? "i-pencil" : "i-eye"} size="sm" />
            <span className="hide-sm">{showPreview ? "编辑" : "预览"}</span>
          </Button>
          <ThemeSwitch compact />
          <Button
            variant="primary"
            size="sm"
            disabled={saving}
            onClick={() => {
              void saveDraft();
            }}
          >
            <Icon name="i-check" size="sm" />
            {saving ? "保存中…" : "保存草稿"}
          </Button>
        </div>
      </header>

      <div className="editor-meta">
        <div className="meta-title">
          <span className="prefix">标题</span>
          <input
            ref={titleInput}
            type="text"
            aria-label="页面标题"
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            placeholder="页面标题"
            maxLength={200}
          />
        </div>
        <div className="meta-slug">
          <span className="prefix">
            {versionLabel ? `/${versionLabel}/` : "/"}
          </span>
          <input
            ref={slugInput}
            type="text"
            aria-label="页面路径"
            value={slug}
            onChange={(event) => setSlug(event.target.value)}
            placeholder="page-slug"
            spellCheck={false}
            maxLength={80}
          />
        </div>
        <VisibilityBadge visibility={visibility} />
        {admin ? (
          <>
            <label
              style={{
                display: "inline-flex",
                alignItems: "center",
                gap: 6,
                fontSize: "12.5px",
                marginLeft: 2,
              }}
            >
              可见性
              <select
                className="select select-sm"
                aria-label="页面可见性"
                style={{ width: 86 }}
                value={visibility}
                disabled={visibilityBusy}
                onChange={(event) => {
                  void updateVisibility(event.target.value);
                }}
              >
                <option value="public">公开</option>
                <option value="internal">内部</option>
              </select>
            </label>
            {draft.published ? (
              <Button
                variant="ghost"
                size="sm"
                style={{ color: "var(--red)" }}
                disabled={unpublishing}
                onClick={() => {
                  void unpublish();
                }}
              >
                下线
              </Button>
            ) : null}
          </>
        ) : null}
        <span className="meta-spacer" />
        <span>作者 {draft.authorName || "—"}</span>
        <span>·</span>
        <span>{draft.published ? "已有发布快照" : "尚无发布快照"}</span>
      </div>

      <div className={`editor-split${showPreview ? " show-preview" : ""}`}>
        <section
          className="editor-pane"
          id="markdown-editor"
          tabIndex={-1}
          aria-label="Markdown 编辑器"
        >
          <div className="pane-head">
            <span className="pane-title">Markdown</span>
            <div
              className="toolbar"
              role="toolbar"
              aria-label="格式工具栏"
            >
              <button
                className="tool-btn"
                type="button"
                title="加粗"
                aria-label="加粗"
                onClick={() => insertSnippet("**加粗文本**")}
              >
                <strong>B</strong>
              </button>
              <button
                className="tool-btn"
                type="button"
                title="斜体"
                aria-label="斜体"
                onClick={() => insertSnippet("*斜体文本*")}
              >
                <em style={{ fontFamily: "var(--font-serif)" }}>I</em>
              </button>
              <span className="tool-sep" aria-hidden="true" />
              <button
                className="tool-btn"
                type="button"
                title="二级标题"
                aria-label="二级标题"
                onClick={() => insertSnippet("## 小节标题", "block")}
              >
                H
              </button>
              <button
                className="tool-btn"
                type="button"
                title="文档链接"
                aria-label="插入文档链接"
                onClick={() => insertSnippet("[链接文字](page-slug)")}
              >
                <Icon name="i-link" size="sm" />
              </button>
              <button
                className="tool-btn"
                type="button"
                title="行内代码"
                aria-label="行内代码"
                onClick={() => insertSnippet("`代码`")}
              >
                <Icon name="i-code" size="sm" />
              </button>
              <span className="tool-sep" aria-hidden="true" />
              <button
                className="tool-btn"
                type="button"
                title="无序列表"
                aria-label="无序列表"
                onClick={() => insertSnippet("- 列表项", "block")}
              >
                <Icon name="i-list" size="sm" />
              </button>
              <button
                className="tool-btn"
                type="button"
                title="提示块"
                aria-label="提示块"
                onClick={() =>
                  insertSnippet("> **提示**\n> 在这里填写提示内容", "block")
                }
              >
                <span
                  style={{
                    fontFamily: "var(--font-serif)",
                    fontSize: 17,
                    lineHeight: 1,
                  }}
                >
                  “
                </span>
              </button>
              <span className="tool-sep" aria-hidden="true" />
              <button
                className="tool-btn"
                type="button"
                title="上传并插入图片"
                aria-label="上传并插入图片"
                disabled={uploading}
                onClick={() => attachmentInput.current?.click()}
              >
                <Icon name="i-image" size="sm" />
              </button>
              <button
                className="tool-btn"
                type="button"
                title="上传并插入附件"
                aria-label="上传并插入附件"
                disabled={uploading}
                onClick={() => attachmentInput.current?.click()}
              >
                <Icon name="i-paperclip" size="sm" />
              </button>
            </div>
          </div>
          <div className="editor-body">
            <MarkdownEditor
              initial={initialBody}
              onChange={setBody}
              onReady={(insert) => {
                insertAtCursor.current = insert;
              }}
              onPasteFiles={(files) => {
                if (!uploading) void uploadAttachments(files);
              }}
            />
          </div>
        </section>

        <section className="preview-pane" aria-label="实时预览">
          <div className="pane-head preview-head">
            <div
              style={{ display: "flex", alignItems: "center", gap: 10 }}
            >
              <span className="pane-title">实时预览</span>
              <span className="preview-label">
                <Icon name="i-globe" size="sm" />
                公开门户样式{versionLabel ? ` · ${versionLabel}` : ""}
              </span>
            </div>
            <VisibilityBadge visibility={visibility} />
          </div>
          <div className="preview-inner">
            <article className="preview-doc">
              {body.trim() ? (
                <MarkdownView source={body} linkTargets={linkTargets} />
              ) : (
                <p className="muted">
                  正文为空，左侧输入 Markdown 后会实时预览。
                </p>
              )}
            </article>
          </div>
        </section>
      </div>

      <footer className="editor-statusbar">
        <span>Markdown</span>
        <span>{body.length} 字符</span>
        <span>{lineCount} 行</span>
        <div className="right">
          <span>草稿编辑不影响已发布快照</span>
          <span className="live">实时预览</span>
        </div>
      </footer>

      <input
        ref={attachmentInput}
        type="file"
        className="sr-only"
        aria-label="上传附件"
        tabIndex={-1}
        onChange={handleAttachmentInput}
        disabled={uploading}
      />
    </div>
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