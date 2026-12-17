"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { api, ApiError } from "@/lib/api";
import type {
  DraftPage,
  ImportedSpec,
  ProjectDetail,
  ProjectSummary,
  Session,
  SpecSummary,
  VersionPages,
} from "@/lib/types";
import { canWrite, isAdmin } from "@/lib/types";
import { Missing } from "./missing";
import { SpecImportDialog } from "./spec-import";
import { WorkspaceShell } from "./shell/workspace-shell";
import type { QuickSearchItem } from "./shell/quick-search";
import { Badge } from "./ui/badge";
import { Button, buttonClassName } from "./ui/button";
import { Field } from "./ui/field";
import { Icon } from "./ui/icon";
import { Modal } from "./ui/modal";
import { useToast } from "./ui/toast";

function formatDateTime(value: string | null | undefined): string {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  const pad = (part: number) => String(part).padStart(2, "0");
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(
    date.getDate(),
  )} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
}

function resolvePortalOrigin(
  hostLabel: string,
  parentDomain: string,
): string | null {
  if (typeof window === "undefined" || !hostLabel) return null;
  const trimmedParent = parentDomain
    .trim()
    .toLowerCase()
    .replace(/^\.+/, "")
    .replace(/\.+$/, "");
  const hostname = window.location.hostname.toLowerCase();
  const isLocal =
    hostname === "localhost" ||
    hostname === "127.0.0.1" ||
    hostname.endsWith(".localhost");
  const parent = (trimmedParent || (isLocal ? "localhost" : "")).replace(
    /:\d+$/,
    "",
  );
  if (!parent) return null;
  const port = window.location.port ? `:${window.location.port}` : "";
  return `${window.location.protocol}//${hostLabel}.${parent}${port}`;
}

function VisibilityBadge({ visibility }: { visibility: string }) {
  const isPublic = visibility === "public";
  return (
    <Badge variant={isPublic ? "public" : "internal"}>
      <Icon name={isPublic ? "i-globe" : "i-lock"} />
      {isPublic ? "公开" : "内部"}
    </Badge>
  );
}

function SnapshotBadge({ published }: { published: boolean }) {
  return (
    <Badge variant={published ? "published" : "draft"}>
      {published ? "已有快照" : "尚未发布"}
    </Badge>
  );
}

export function VersionScreen({
  projectId,
  versionId,
  parentDomain = "",
}: {
  projectId: string;
  versionId: string;
  parentDomain?: string;
}) {
  const router = useRouter();
  const { toast } = useToast();
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [version, setVersion] = useState<VersionPages | null>(null);
  const [session, setSession] = useState<Session | null>(null);
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [specs, setSpecs] = useState<SpecSummary[]>([]);
  const [specsLoading, setSpecsLoading] = useState(false);
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [portalOrigin, setPortalOrigin] = useState<string | null>(null);
  const [newPageOpen, setNewPageOpen] = useState(false);
  const [publishOpen, setPublishOpen] = useState(false);
  const [importOpen, setImportOpen] = useState(false);

  const hostLabel = project?.hostLabel ?? "";
  const writer =
    project !== null &&
    version !== null &&
    canWrite(project.role) &&
    version.access === "draft";

  useEffect(() => {
    let live = true;
    setProject(null);
    setVersion(null);
    setSession(null);
    setProjects([]);
    setSpecs([]);
    setMissing(false);
    setError("");
    Promise.all([
      api<ProjectDetail>(`/api/projects/${projectId}`),
      api<VersionPages>(`/api/projects/${projectId}/versions/${versionId}`),
      api<Session>("/api/me"),
      api<ProjectSummary[]>("/api/projects"),
    ])
      .then(([nextProject, nextVersion, nextSession, nextProjects]) => {
        if (!live) return;
        setProject(nextProject);
        setVersion(nextVersion);
        setSession(nextSession);
        setProjects(nextProjects);
      })
      .catch((caught: unknown) => {
        if (!live) return;
        if (caught instanceof ApiError && caught.status === 401) {
          window.location.assign("/");
          return;
        }
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setError("没有打开版本");
      });
    return () => {
      live = false;
    };
  }, [projectId, versionId]);

  useEffect(() => {
    if (!hostLabel) {
      setPortalOrigin(null);
      return;
    }
    setPortalOrigin(resolvePortalOrigin(hostLabel, parentDomain));
  }, [hostLabel, parentDomain]);

  useEffect(() => {
    if (!writer) {
      setSpecs([]);
      setSpecsLoading(false);
      return;
    }
    let live = true;
    setSpecsLoading(true);
    api<SpecSummary[]>(`/api/projects/${projectId}/versions/${versionId}/specs`)
      .then((next) => {
        if (!live) return;
        setSpecs(next);
        setSpecsLoading(false);
      })
      .catch((caught: unknown) => {
        if (!live) return;
        setSpecsLoading(false);
        if (caught instanceof ApiError && caught.status === 401) {
          window.location.assign("/");
          return;
        }
        setSpecs([]);
      });
    return () => {
      live = false;
    };
  }, [projectId, versionId, writer]);

  if (missing) return <Missing />;
  if (!project || !version || !session) {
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

  const admin = isAdmin(project.role);
  const versionLabel = version.label;
  const versionState = project.versions.find((item) => item.id === versionId);
  const publishedAt = versionState?.publishedAt ?? null;
  const publishedText = publishedAt
    ? `最近发布于 ${formatDateTime(publishedAt)}`
    : version.published
      ? "已发布"
      : "尚未发布";
  const portalUrl = portalOrigin
    ? `${portalOrigin}/v/${encodeURIComponent(version.label)}`
    : null;
  const pageQuickItems: QuickSearchItem[] = version.pages.map((page) => ({
    id: `page-${page.nodeId}`,
    title: page.title,
    subtitle: `页面 · ${version.label} · /${page.slug}`,
    href: `/projects/${projectId}/versions/${versionId}/pages/${page.nodeId}`,
    icon: "i-file",
  }));

  function handleUnauthorized() {
    window.location.assign("/");
  }

  function handleActionError(caught: unknown, fallback: string) {
    if (caught instanceof ApiError && caught.status === 401) {
      handleUnauthorized();
      return;
    }
    const message =
      caught instanceof ApiError && caught.message ? caught.message : fallback;
    setError(message);
    toast(message, { warn: true });
  }

  async function switchOrganization(organizationId: string) {
    setError("");
    try {
      await api("/api/session/organization", {
        method: "POST",
        body: JSON.stringify({ organizationId }),
      });
      window.location.assign("/");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        handleUnauthorized();
        return;
      }
      const message =
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有切换组织";
      setError(message);
      toast(message, { warn: true });
    }
  }

  async function logout() {
    try {
      await api("/api/logout", { method: "POST" });
    } catch (caught) {
      if (!(caught instanceof ApiError && caught.status === 401)) {
        const message =
          caught instanceof ApiError && caught.message
            ? caught.message
            : "没有退出";
        toast(message, { warn: true });
        return;
      }
    }
    window.location.assign("/");
  }

  function handlePageCreated(page: DraftPage) {
    setNewPageOpen(false);
    router.push(
      `/projects/${projectId}/versions/${versionId}/pages/${page.nodeId}`,
    );
  }

  function handlePublished() {
    setError("");
    setPublishOpen(false);
    const publishedNow = new Date().toISOString();
    setVersion((current) =>
      current
        ? {
            ...current,
            published: true,
            pages: current.pages.map((page) => ({
              ...page,
              published: true,
            })),
            groups: current.groups.map((group) => ({
              ...group,
              published: true,
            })),
          }
        : current,
    );
    setProject((current) =>
      current
        ? {
            ...current,
            versions: current.versions.map((item) =>
              item.id === versionId
                ? { ...item, published: true, publishedAt: publishedNow }
                : item,
            ),
          }
        : current,
    );
    toast(
      `已发布 ${versionLabel}。当前草稿已写成这一版的新快照；latest 保持不变。`,
    );
  }

  function handleImported(imported: ImportedSpec) {
    setError("");
    toast(
      `已保存草稿：${imported.label || "这份规格"}（${imported.operationCount} 个操作，${imported.groups.length} 个分组）。`,
    );
    void (async () => {
      try {
        const [nextSpecs, nextVersion] = await Promise.all([
          api<SpecSummary[]>(
            `/api/projects/${projectId}/versions/${versionId}/specs`,
          ),
          api<VersionPages>(
            `/api/projects/${projectId}/versions/${versionId}`,
          ),
        ]);
        setSpecs(nextSpecs);
        setVersion(nextVersion);
      } catch (caught) {
        if (caught instanceof ApiError && caught.status === 401) {
          handleUnauthorized();
          return;
        }
        setError("规格已保存，但刷新版本内容失败。请刷新页面查看最新列表。");
      }
    })();
  }

  async function toggleVisibility(nodeId: string, current: string) {
    setError("");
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
                group.nodeId === nodeId
                  ? { ...group, visibility: next }
                  : group,
              ),
            }
          : currentVersion,
      );
      toast("可见性已更新。门户下次读取就会按这个值过滤。");
    } catch (caught) {
      handleActionError(caught, "没有改可见性");
    }
  }

  async function unpublishGroup(nodeId: string) {
    setError("");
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
                group.nodeId === nodeId
                  ? { ...group, published: false }
                  : group,
              ),
            }
          : currentVersion,
      );
      toast("已下线。草稿还在。");
    } catch (caught) {
      handleActionError(caught, "没有下线");
    }
  }

  const statusBanner = writer ? (
    version.published ? (
      <div className="banner banner-success" role="status">
        <Icon name="i-check-circle" />
        <div className="grow">
          <strong>这一版已有发布快照。</strong>
          再次发布会把当前未删除草稿写成新快照；可见性保持不变；latest
          不会自动切换。当前 API 尚未提供逐项草稿差异与待发布摘要。
        </div>
        <Button size="sm" onClick={() => setPublishOpen(true)}>
          查看发布说明
        </Button>
      </div>
    ) : (
      <div className="banner banner-warn" role="status">
        <Icon name="i-alert" />
        <div className="grow">
          <strong>这一版尚未发布。</strong>
          发布后，这一版所有未删除草稿会写成新快照；可见性保持不变；latest
          不会自动切换。
        </div>
        <Button
          size="sm"
          onClick={() => setPublishOpen(true)}
          style={{ borderColor: "var(--amber-line)" }}
        >
          查看发布说明
        </Button>
      </div>
    )
  ) : (
    <div className="banner banner-info" role="status">
      <Icon name="i-info" />
      <div className="grow">
        你看到的是这一版的已发布快照。草稿、规格导入与发布仅对编辑者与项目管理员开放。
      </div>
    </div>
  );

  return (
    <>
      <WorkspaceShell
        session={session}
        projects={projects}
        currentProjectId={projectId}
        breadcrumbs={[
          { label: session.organizationName, href: "/" },
          { label: project.displayName, href: `/projects/${projectId}` },
          { label: version.label },
        ]}
        onSwitchOrganization={switchOrganization}
        onLogout={logout}
        extraQuickItems={pageQuickItems}
      >
        <main className="page" id="main">
          <div className="version-hero">
            <div>
              <div className="eyebrow">
                <Icon name="i-layers" size="sm" />
                版本工作区 ·{" "}
                {version.access === "draft" ? "草稿" : "已发布快照"}
              </div>
              <h1>
                {version.label}
                {version.published ? (
                  <Badge variant="published">已发布</Badge>
                ) : (
                  <Badge variant="draft">尚未发布</Badge>
                )}
                {version.latest ? <Badge variant="latest">latest</Badge> : null}
              </h1>
              <p className="desc">
                {project.displayName} · {publishedText} ·{" "}
                {version.latest ? "latest 指向本版" : "latest 不是本版"}
                {writer ? "" : " · 只读快照视图"}
              </p>
            </div>
            <div className="page-actions">
              {portalUrl ? (
                <a
                  className="btn"
                  href={portalUrl}
                  title={
                    version.published
                      ? undefined
                      : "这一版尚未发布，门户可能按不存在处理"
                  }
                >
                  <Icon name="i-external" size="sm" />
                  在门户查看
                </a>
              ) : (
                <span
                  className="btn"
                  aria-disabled="true"
                  title="当前部署未配置门户父域名"
                >
                  <Icon name="i-external" size="sm" />
                  在门户查看
                </span>
              )}
              {writer ? (
                <Button variant="primary" onClick={() => setPublishOpen(true)}>
                  <Icon name="i-upload" size="sm" />
                  发布这一版
                </Button>
              ) : null}
            </div>
          </div>

          {error ? (
            <div
              className="banner banner-warn"
              role="alert"
              style={{ marginBottom: 14 }}
            >
              <Icon name="i-alert" />
              <div className="grow">{error}</div>
            </div>
          ) : null}

          {statusBanner}

          <div className="version-grid">
            <div>
              <section
                className="content-card"
                aria-labelledby="version-pages-title"
              >
                <div className="content-card-head">
                  <h2 id="version-pages-title">
                    页面
                    <Badge variant="neutral">{version.pages.length}</Badge>
                  </h2>
                  {writer ? (
                    <Button size="sm" onClick={() => setNewPageOpen(true)}>
                      <Icon name="i-plus" size="sm" />
                      新建页面
                    </Button>
                  ) : null}
                </div>
                <div>
                  {version.pages.length === 0 ? (
                    <p
                      className="muted"
                      style={{ padding: "16px 20px", fontSize: "13px" }}
                    >
                      {version.access === "draft"
                        ? "还没有页面。新建页面后可以直接进入编辑器写正文。"
                        : "这一版还没有已发布页面。"}
                    </p>
                  ) : (
                    version.pages.map((page) => {
                      const href = `/projects/${projectId}/versions/${versionId}/pages/${page.nodeId}`;
                      return (
                        <div className="content-row" key={page.nodeId}>
                          <span className="content-icon">
                            <Icon name="i-file" />
                          </span>
                          <div className="content-main">
                            <div className="content-title-row">
                              <Link className="content-title" href={href}>
                                {page.title}
                              </Link>
                              <span className="content-slug">
                                /{page.slug}
                              </span>
                            </div>
                            <div className="content-sub">
                              <VisibilityBadge visibility={page.visibility} />
                              <SnapshotBadge published={page.published} />
                              {page.authorName ? (
                                <>
                                  <span className="sep">·</span>
                                  <span>{page.authorName}</span>
                                </>
                              ) : null}
                            </div>
                          </div>
                          <div className="content-actions">
                            <Link
                              className={buttonClassName({
                                variant: "ghost",
                                size: "sm",
                              })}
                              href={href}
                            >
                              <Icon name="i-pencil" size="sm" />
                              {writer ? "编辑" : "查看"}
                            </Link>
                          </div>
                        </div>
                      );
                    })
                  )}
                </div>
              </section>

              <section
                className="content-card"
                aria-labelledby="version-groups-title"
              >
                <div className="content-card-head">
                  <div>
                    <h2 id="version-groups-title">
                      API 分组
                      <Badge variant="neutral">{version.groups.length}</Badge>
                    </h2>
                    <p className="section-sub" style={{ marginTop: 3 }}>
                      分组由导入的 OpenAPI 规格生成，操作来自规格草稿。
                    </p>
                  </div>
                  {writer ? (
                    <Button size="sm" onClick={() => setImportOpen(true)}>
                      <Icon name="i-upload" size="sm" />
                      导入规格
                    </Button>
                  ) : null}
                </div>
                <div>
                  {version.groups.length === 0 ? (
                    <p
                      className="muted"
                      style={{ padding: "16px 20px", fontSize: "13px" }}
                    >
                      {writer
                        ? "还没有 API 分组。导入 OpenAPI 规格后会按 tag 生成草稿分组。"
                        : "这一版还没有已发布的 API 分组。"}
                    </p>
                  ) : (
                    version.groups.map((group) => (
                      <div
                        className="content-row"
                        key={group.nodeId}
                        id={`group-${group.nodeId}`}
                      >
                        <span className="content-icon api">
                          <Icon name="i-braces" />
                        </span>
                        <div className="content-main">
                          <div className="content-title-row">
                            <span className="content-title">{group.title}</span>
                            <span className="content-slug">
                              /{group.slug}
                            </span>
                          </div>
                          <div className="content-sub">
                            <VisibilityBadge visibility={group.visibility} />
                            <SnapshotBadge published={group.published} />
                          </div>
                        </div>
                        {admin ? (
                          <div className="content-actions">
                            <Button
                              variant="ghost"
                              size="sm"
                              onClick={() =>
                                void toggleVisibility(
                                  group.nodeId,
                                  group.visibility,
                                )
                              }
                            >
                              {group.visibility === "public"
                                ? "改为内部"
                                : "改为公开"}
                            </Button>
                            {group.published ? (
                              <Button
                                variant="ghost"
                                size="sm"
                                style={{ color: "var(--red)" }}
                                onClick={() => void unpublishGroup(group.nodeId)}
                              >
                                下线
                              </Button>
                            ) : null}
                          </div>
                        ) : null}
                      </div>
                    ))
                  )}
                </div>
              </section>

              <p className="muted" style={{ fontSize: "12.5px" }}>
                只有项目管理员可以修改可见性与下线；编辑者可以编辑草稿、导入规格并发布整个版本。
              </p>
            </div>

            <aside className="rail" aria-label="发布与规格">
              <section className="rail-card" aria-labelledby="release-title">
                <div className="rail-head">
                  <h3 id="release-title">发布状态</h3>
                  <Badge variant={version.published ? "published" : "draft"}>
                    {version.published ? "已有快照" : "尚未发布"}
                  </Badge>
                </div>
                <div className="rail-body">
                  <div className="release-state">
                    <span
                      className={
                        version.published ? "status-dot" : "status-dot draft"
                      }
                    />
                    <span>
                      {version.published ? "已有发布快照" : "尚未发布"}
                    </span>
                  </div>
                  <p className="rail-note">
                    当前版本共 {version.pages.length} 篇页面、
                    {version.groups.length} 个 API
                    分组。逐项草稿差异与待发布摘要暂未提供，发布前无法列出具体变更。
                  </p>
                  {writer ? (
                    <Button
                      variant="primary"
                      block
                      onClick={() => setPublishOpen(true)}
                    >
                      <Icon name="i-upload" size="sm" />
                      发布 {version.label}
                    </Button>
                  ) : null}
                  <p className="rail-note">
                    发布把本版全部草稿提升为已发布快照。可见性保持节点上已有的值；latest
                    不会自动切换。
                  </p>
                </div>
              </section>

              <section className="rail-card" aria-labelledby="specs-title">
                <div className="rail-head">
                  <h3 id="specs-title">OpenAPI 规格</h3>
                  {writer ? (
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => setImportOpen(true)}
                    >
                      <Icon name="i-plus" size="sm" />
                      导入
                    </Button>
                  ) : null}
                </div>
                <div className="rail-body">
                  {!writer ? (
                    <p className="rail-note">
                      已发布快照视图不提供规格草稿列表；草稿规格由编辑者与项目管理员管理。
                    </p>
                  ) : specsLoading ? (
                    <p className="muted" style={{ fontSize: "12.5px" }}>
                      正在读取规格…
                    </p>
                  ) : specs.length === 0 ? (
                    <p className="rail-note">还没有导入规格。</p>
                  ) : (
                    <div className="spec-list">
                      {specs.map((spec) => {
                        const updated = formatDateTime(spec.updatedAt);
                        return (
                          <div className="spec-item" key={spec.specId}>
                            <Icon name="i-braces" />
                            <div className="meta">
                              <div className="name">
                                {spec.label || "（无标题）"}
                              </div>
                              <div className="sub">
                                {spec.operationCount} 个操作
                                {updated ? ` · 更新于 ${updated}` : ""}
                              </div>
                            </div>
                            <Badge variant="draft">草稿</Badge>
                          </div>
                        );
                      })}
                    </div>
                  )}
                  <p className="rail-note">
                    再次导入相同规格只覆盖草稿，不影响已发布副本；解析失败会整次拒绝，不写入半份数据。
                  </p>
                </div>
              </section>

              <section className="rail-card" aria-labelledby="export-title">
                <div className="rail-head">
                  <h3 id="export-title">导出</h3>
                  <Badge variant="neutral">待接入</Badge>
                </div>
                <div className="rail-body">
                  <p className="rail-note">
                    后端暂未提供导出接口，Markdown 与 OpenAPI
                    导出将在接口接入后开放。
                  </p>
                </div>
              </section>
            </aside>
          </div>
        </main>
      </WorkspaceShell>

      <NewPageDialog
        projectId={projectId}
        versionId={versionId}
        open={newPageOpen}
        onClose={() => setNewPageOpen(false)}
        onCreated={handlePageCreated}
        onUnauthorized={handleUnauthorized}
      />

      <PublishDialog
        projectId={projectId}
        versionId={versionId}
        versionLabel={version.label}
        projectName={project.displayName}
        pageCount={version.pages.length}
        groupCount={version.groups.length}
        open={publishOpen}
        onClose={() => setPublishOpen(false)}
        onPublished={handlePublished}
        onUnauthorized={handleUnauthorized}
      />

      {writer ? (
        <SpecImportDialog
          projectId={projectId}
          versionId={versionId}
          specs={specs}
          open={importOpen}
          onClose={() => setImportOpen(false)}
          onImported={handleImported}
          onUnauthorized={handleUnauthorized}
        />
      ) : null}
    </>
  );
}

function NewPageDialog({
  projectId,
  versionId,
  open,
  onClose,
  onCreated,
  onUnauthorized,
}: {
  projectId: string;
  versionId: string;
  open: boolean;
  onClose: () => void;
  onCreated: (page: DraftPage) => void;
  onUnauthorized: () => void;
}) {
  const [title, setTitle] = useState("");
  const [slug, setSlug] = useState("");
  const [titleError, setTitleError] = useState("");
  const [slugError, setSlugError] = useState("");
  const [formError, setFormError] = useState("");
  const [busy, setBusy] = useState(false);
  const titleRef = useRef<HTMLInputElement>(null);
  const slugRef = useRef<HTMLInputElement>(null);

  function reset() {
    setTitle("");
    setSlug("");
    setTitleError("");
    setSlugError("");
    setFormError("");
  }

  function handleClose() {
    if (busy) return;
    reset();
    onClose();
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setTitleError("");
    setSlugError("");
    setFormError("");
    if (!title.trim()) {
      setTitleError("请填写标题。");
      titleRef.current?.focus();
      return;
    }
    if (!slug.trim()) {
      setSlugError("请填写路径。");
      slugRef.current?.focus();
      return;
    }
    setBusy(true);
    try {
      const page = await api<DraftPage>(
        `/api/projects/${projectId}/versions/${versionId}/pages`,
        {
          method: "POST",
          body: JSON.stringify({ title, slug, body: "" }),
        },
      );
      reset();
      onCreated(page);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      const message =
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有建成页面";
      if (message.includes("标题")) {
        setTitleError(message);
        titleRef.current?.focus();
      } else if (
        message.includes("路径") ||
        message.toLowerCase().includes("slug")
      ) {
        setSlugError(message);
        slugRef.current?.focus();
      } else {
        setFormError(message);
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="新建页面"
      subtitle="先填写标题与路径；创建后会进入编辑器继续写正文，正文从空白开始。"
      initialFocusRef={titleRef}
      closeOnBackdrop={!busy}
      showCloseButton={!busy}
      form={{ onSubmit: submit, noValidate: true }}
      footer={
        <>
          <Button disabled={busy} onClick={handleClose}>
            取消
          </Button>
          <Button type="submit" variant="primary" disabled={busy}>
            {busy ? "创建中…" : "创建并编辑"}
          </Button>
        </>
      }
    >
      <Field
        label="标题"
        htmlFor="new-page-title"
        required
        error={titleError}
      >
        <input
          ref={titleRef}
          id="new-page-title"
          className="input"
          name="title"
          type="text"
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          placeholder="快速开始"
          maxLength={200}
        />
      </Field>
      <Field
        label="路径"
        htmlFor="new-page-slug"
        required
        error={slugError}
        hint="只使用小写字母、数字和连字符，例如 getting-started。路径在同一版本内不能重复。"
      >
        <input
          ref={slugRef}
          id="new-page-slug"
          className="input mono"
          name="slug"
          type="text"
          value={slug}
          onChange={(event) => setSlug(event.target.value)}
          placeholder="getting-started"
          maxLength={80}
        />
      </Field>
      <div className="banner" style={{ background: "var(--surface-sunken)" }}>
        <Icon
          name="i-info"
          size="sm"
          style={{ color: "var(--muted)", marginTop: 2 }}
        />
        <div className="grow">
          新页面默认可见性为内部；创建成功后会自动跳到编辑器继续写正文。
        </div>
      </div>
      {formError ? (
        <p className="field-error" role="alert">
          <Icon name="i-alert" size="sm" />
          <span>{formError}</span>
        </p>
      ) : null}
    </Modal>
  );
}

function PublishDialog({
  projectId,
  versionId,
  versionLabel,
  projectName,
  pageCount,
  groupCount,
  open,
  onClose,
  onPublished,
  onUnauthorized,
}: {
  projectId: string;
  versionId: string;
  versionLabel: string;
  projectName: string;
  pageCount: number;
  groupCount: number;
  open: boolean;
  onClose: () => void;
  onPublished: () => void;
  onUnauthorized: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const cancelRef = useRef<HTMLButtonElement>(null);

  function handleClose() {
    if (busy) return;
    setError("");
    onClose();
  }

  async function confirm() {
    setError("");
    setBusy(true);
    try {
      await api(`/api/projects/${projectId}/versions/${versionId}/publish`, {
        method: "POST",
      });
      setError("");
      onPublished();
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有发布",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title={`发布 ${versionLabel}`}
      subtitle="以下为通用发布说明；当前 API 尚未提供逐项草稿差异与待发布摘要。"
      initialFocusRef={cancelRef}
      closeOnBackdrop={!busy}
      showCloseButton={!busy}
      footer={
        <>
          <span className="left">
            {versionLabel} · {projectName}
          </span>
          <button
            ref={cancelRef}
            type="button"
            className="btn"
            disabled={busy}
            onClick={handleClose}
          >
            取消
          </button>
          <Button
            variant="primary"
            disabled={busy}
            onClick={() => {
              void confirm();
            }}
          >
            <Icon name="i-upload" size="sm" />
            {busy ? "发布中…" : `确认发布 ${versionLabel}`}
          </Button>
        </>
      }
    >
      <ul className="summary-list">
        <li>
          <Icon name="i-check-circle" size="sm" />
          <span>
            本次发布覆盖当前版本的全部未删除草稿：{pageCount} 篇页面、
            {groupCount} 个 API 分组。
          </span>
        </li>
        <li>
          <Icon name="i-check-circle" size="sm" />
          <span>可见性保持节点上已有的值，不会改变。</span>
        </li>
        <li>
          <Icon name="i-check-circle" size="sm" />
          <span>草稿规格会冻结为这一版的已发布副本；草稿仍保留。</span>
        </li>
        <li>
          <Icon name="i-alert" size="sm" className="warn" />
          <span>
            latest 不会自动切换；其它版本的内容不受影响。
          </span>
        </li>
      </ul>
      <div className="banner" style={{ background: "var(--surface-sunken)" }}>
        <Icon
          name="i-info"
          size="sm"
          style={{ color: "var(--muted)", marginTop: 2 }}
        />
        <div className="grow">
          发布只更新已发布快照。下线是单独的节点级操作，仅项目管理员可以执行。逐项草稿差异与待发布摘要将在第二批
          API 字段接入后显示。
        </div>
      </div>
      {error ? (
        <p className="field-error" role="alert">
          <Icon name="i-alert" size="sm" />
          <span>{error}</span>
        </p>
      ) : null}
    </Modal>
  );
}