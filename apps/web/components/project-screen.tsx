"use client";

import Link from "next/link";
import {
  useEffect,
  useRef,
  useState,
  type CSSProperties,
  type ChangeEvent,
  type FormEvent,
} from "react";
import { api, ApiError } from "@/lib/api";
import type {
  Member,
  PortalConfig,
  ProjectDetail,
  ProjectSummary,
  Session,
  UploadedAttachment,
  VersionState,
} from "@/lib/types";
import {
  canAssignProjectRoles,
  canManageMembers,
  isAdmin,
  roleLabel,
} from "@/lib/types";
import { Missing } from "./missing";
import { ProjectSearch } from "./project-search";
import { WorkspaceShell } from "./shell/workspace-shell";
import type { QuickSearchItem } from "./shell/quick-search";
import { Badge } from "./ui/badge";
import { Button, buttonClassName } from "./ui/button";
import { ConfirmDialog } from "./ui/confirm-dialog";
import { Field } from "./ui/field";
import { Icon } from "./ui/icon";
import { Avatar, ProjectMark, initialOf } from "./ui/identity";
import { Modal } from "./ui/modal";
import { Tabs, type TabItem } from "./ui/tabs";
import { useToast } from "./ui/toast";

const PRESET_COLORS = [
  { name: "云杉绿", hex: "#135c46" },
  { name: "钴蓝", hex: "#1f4bb8" },
  { name: "朱砂", hex: "#b8431f" },
  { name: "梅紫", hex: "#7a3b63" },
  { name: "青碧", hex: "#0f6b66" },
  { name: "墨黑", hex: "#191714" },
] as const;

const HEX_COLOR = /^#[0-9A-Fa-f]{6}$/;

function isHexColor(value: string): boolean {
  return HEX_COLOR.test(value.trim());
}

function formatDateTime(value: string): string {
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

function fallbackCopy(text: string): boolean {
  if (typeof document === "undefined") return false;
  try {
    const textarea = document.createElement("textarea");
    textarea.value = text;
    textarea.setAttribute("readonly", "");
    textarea.style.position = "fixed";
    textarea.style.opacity = "0";
    document.body.appendChild(textarea);
    textarea.select();
    const copied = document.execCommand("copy");
    document.body.removeChild(textarea);
    return copied;
  } catch {
    return false;
  }
}

export function ProjectScreen({
  projectId,
  parentDomain = "",
}: {
  projectId: string;
  parentDomain?: string;
}) {
  const { toast } = useToast();
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [session, setSession] = useState<Session | null>(null);
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [members, setMembers] = useState<Member[]>([]);
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [activeTab, setActiveTab] = useState("versions");
  const [newVersionOpen, setNewVersionOpen] = useState(false);
  const [confirmMember, setConfirmMember] = useState<Member | null>(null);
  const [removeBusy, setRemoveBusy] = useState(false);
  const [removeError, setRemoveError] = useState("");
  const [portalOrigin, setPortalOrigin] = useState<string | null>(null);

  const hostLabel = project?.hostLabel;
  const ready = project !== null && session !== null;
  const projectRole = project?.role ?? null;

  useEffect(() => {
    let live = true;
    Promise.all([
      api<ProjectDetail>(`/api/projects/${projectId}`),
      api<Session>("/api/me"),
      api<Member[]>(`/api/projects/${projectId}/members`),
      api<ProjectSummary[]>("/api/projects"),
    ])
      .then(([nextProject, nextSession, nextMembers, nextProjects]) => {
        if (!live) return;
        setProject(nextProject);
        setSession(nextSession);
        setMembers(nextMembers);
        setProjects(nextProjects);
      })
      .catch((caught: unknown) => {
        if (!live) return;
        if (caught instanceof ApiError && caught.status === 401) {
          window.location.assign("/");
          return;
        }
        if (caught instanceof ApiError && caught.status === 404) {
          setMissing(true);
        } else {
          setError("没有打开项目");
        }
      });
    return () => {
      live = false;
    };
  }, [projectId]);

  useEffect(() => {
    if (!hostLabel) {
      setPortalOrigin(null);
      return;
    }
    setPortalOrigin(resolvePortalOrigin(hostLabel, parentDomain));
  }, [hostLabel, parentDomain]);

  useEffect(() => {
    if (!ready) return;
    const allowed = isAdmin(projectRole)
      ? ["versions", "appearance", "members", "search"]
      : ["versions", "members", "search"];
    function applyHash() {
      const hash = window.location.hash.replace(/^#/, "");
      if (allowed.includes(hash)) setActiveTab(hash);
    }
    applyHash();
    window.addEventListener("hashchange", applyHash);
    return () => window.removeEventListener("hashchange", applyHash);
  }, [projectId, ready, projectRole]);

  if (missing) return <Missing />;
  if (!project || !session) {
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

  const signedIn = session;
  const hostLabelValue = project.hostLabel;
  const admin = isAdmin(project.role);
  const assignRoles = canAssignProjectRoles(signedIn.orgRole, project.role);
  const manageMembers = canManageMembers(signedIn.orgRole);
  const latestVersion = project.versions.find((version) => version.latest);
  const latestLabel = latestVersion?.label ?? null;
  const portalUrl = portalOrigin ? `${portalOrigin}/` : null;
  const versionQuickItems: QuickSearchItem[] = project.versions.map(
    (version) => ({
      id: `version-${version.id}`,
      title: `${project.displayName} · ${version.label}`,
      subtitle: `版本 · ${version.published ? "已发布" : "未发布"}${
        version.latest ? " · latest" : ""
      }`,
      href: `/projects/${projectId}/versions/${version.id}`,
      icon: "i-layers",
    }),
  );

  function handleUnauthorized() {
    window.location.assign("/");
  }

  function handleApiError(caught: unknown, fallback: string) {
    if (caught instanceof ApiError && caught.status === 401) {
      handleUnauthorized();
      return;
    }
    setError(caught instanceof ApiError && caught.message ? caught.message : fallback);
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

  function handleTabChange(id: string) {
    setActiveTab(id);
    if (typeof window !== "undefined") {
      const url = new URL(window.location.href);
      url.hash = id;
      window.history.replaceState(null, "", url.toString());
    }
  }

  function handleVersionCreated(version: VersionState) {
    setProject((current) =>
      current
        ? { ...current, versions: [...current.versions, version] }
        : current,
    );
    setNewVersionOpen(false);
    handleTabChange("versions");
    toast(`版本 ${version.label} 已创建，从空白草稿开始。`);
  }

  function applyPortalConfig(next: PortalConfig) {
    setProject((current) =>
      current
        ? {
            ...current,
            displayName: next.displayName,
            primaryColor: next.primaryColor,
            logoAttachmentId: next.logoAttachmentId,
          }
        : current,
    );
  }

  async function makeLatest(version: VersionState) {
    setError("");
    try {
      await api(`/api/projects/${projectId}/latest`, {
        method: "POST",
        body: JSON.stringify({ versionId: version.id }),
      });
      setProject((current) =>
        current
          ? {
              ...current,
              versions: current.versions.map((item) => ({
                ...item,
                latest: item.id === version.id,
              })),
            }
          : current,
      );
      toast(`latest 已指向 ${version.label}。`);
    } catch (caught) {
      handleApiError(caught, "没有设成 latest");
    }
  }

  async function assignRole(userId: string, role: string) {
    setError("");
    try {
      await api(`/api/projects/${projectId}/members/${userId}`, {
        method: "PUT",
        body: JSON.stringify({ role }),
      });
      setMembers((current) =>
        current.map((member) =>
          member.userId === userId
            ? { ...member, projectRole: role === "reader" ? null : role }
            : member,
        ),
      );
      toast(
        `项目角色已更新为「${roleLabel(role === "reader" ? null : role)}」。`,
      );
    } catch (caught) {
      handleApiError(caught, "没有改项目角色");
    }
  }

  async function removeMember(member: Member) {
    setRemoveBusy(true);
    setRemoveError("");
    try {
      await api(`/api/members/${member.userId}`, { method: "DELETE" });
      setConfirmMember(null);
      if (member.email === signedIn.email) {
        window.location.assign("/");
        return;
      }
      setMembers((current) =>
        current.filter((item) => item.userId !== member.userId),
      );
      toast(`已移除 ${member.displayName}。`);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        handleUnauthorized();
        return;
      }
      setRemoveError(
        caught instanceof ApiError && caught.message ? caught.message : "没有移除",
      );
    } finally {
      setRemoveBusy(false);
    }
  }

  async function copyHostLabel() {
    const text = hostLabelValue;
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(text);
      } else {
        throw new Error("clipboard unavailable");
      }
      toast(`已复制主机标签 ${text}`);
    } catch {
      if (fallbackCopy(text)) toast(`已复制主机标签 ${text}`);
      else toast("复制失败，请手动选择主机标签", { warn: true });
    }
  }

  const membersPanel = (
    <>
      <div className="banner banner-info" style={{ marginBottom: 18 }}>
        <Icon name="i-info" />
        <div className="grow">
          项目角色独立于组织角色：<strong>编辑者</strong>
          可以写草稿、导入规格并发布版本；<strong>项目管理员</strong>
          还能管理版本、latest、可见性、下线、门户外观与项目成员。
        </div>
      </div>
      <div className="card card-flush">
        {members.length > 0 ? (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>成员</th>
                  <th>组织角色</th>
                  <th>项目角色</th>
                  <th style={{ textAlign: "right" }}>操作</th>
                </tr>
              </thead>
              <tbody>
                {members.map((member) => {
                  const isSelf = member.email === signedIn.email;
                  return (
                    <tr key={member.userId}>
                      <td>
                        <div className="member-cell">
                          <Avatar
                            name={member.displayName}
                            seed={member.email}
                          />
                          <div>
                            <div className="member-name">
                              {member.displayName}
                              {isSelf ? (
                                <span className="you-tag">你</span>
                              ) : null}
                            </div>
                            <div className="member-mail">{member.email}</div>
                          </div>
                        </div>
                      </td>
                      <td>
                        <Badge variant="role">
                          {roleLabel(member.orgRole)}
                        </Badge>
                      </td>
                      <td>
                        {assignRoles ? (
                          <select
                            className="select select-sm"
                            aria-label={`${member.displayName}的项目角色`}
                            value={member.projectRole ?? "reader"}
                            onChange={(event) =>
                              assignRole(member.userId, event.target.value)
                            }
                            style={{ maxWidth: 150 }}
                          >
                            <option value="project_admin">项目管理员</option>
                            <option value="editor">编辑者</option>
                            <option value="reader">内部读者</option>
                          </select>
                        ) : (
                          <span className="muted">
                            {member.projectRole
                              ? roleLabel(member.projectRole)
                              : "内部读者"}
                          </span>
                        )}
                      </td>
                      <td>
                        <div className="row-actions">
                          {manageMembers && member.orgRole !== "owner" ? (
                            <Button
                              variant="ghost"
                              size="sm"
                              style={{ color: "var(--red)" }}
                              onClick={() => {
                                setRemoveError("");
                                setConfirmMember(member);
                              }}
                            >
                              移除
                            </Button>
                          ) : (
                            <span
                              className="muted"
                              style={{ fontSize: "12.5px" }}
                            >
                              —
                            </span>
                          )}
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        ) : (
          <div className="card-body muted">还没有成员。</div>
        )}
      </div>
      <p className="muted" style={{ fontSize: "12.5px", marginTop: 12 }}>
        只有组织拥有者与组织管理员可以邀请或移除成员；组织拥有者、组织管理员与项目管理员可以指定项目角色。
      </p>
    </>
  );

  const tabs: TabItem[] = [
    {
      id: "versions",
      label: "版本",
      count: project.versions.length,
      panel: (
        <VersionsTab project={project} admin={admin} onMakeLatest={makeLatest} />
      ),
    },
    ...(admin
      ? [
          {
            id: "appearance",
            label: "门户外观",
            panel: (
              <AppearanceTab
                project={project}
                projectId={projectId}
                onSaved={applyPortalConfig}
                onUnauthorized={handleUnauthorized}
              />
            ),
          },
        ]
      : []),
    {
      id: "members",
      label: "成员",
      count: members.length,
      panel: membersPanel,
    },
    {
      id: "search",
      label: "搜索",
      panel: <ProjectSearch projectId={projectId} />,
    },
  ];

  return (
    <>
      <WorkspaceShell
        session={signedIn}
        projects={projects}
        members={members}
        currentProjectId={projectId}
        breadcrumbs={[
          { label: signedIn.organizationName, href: "/" },
          { label: "项目", href: "/" },
          { label: project.displayName },
        ]}
        onSwitchOrganization={switchOrganization}
        onLogout={logout}
        extraQuickItems={versionQuickItems}
      >
        <main className="page" id="main">
          <div className="project-head">
            <div className="project-head-main">
              <ProjectMark
                name={project.displayName}
                seed={project.id}
                size="lg"
              />
              <div>
                <h1>{project.displayName}</h1>
                <div className="project-head-meta">
                  <span className="host-chip">
                    <Icon name="i-globe" size="sm" />
                    {project.hostLabel}
                    <button
                      type="button"
                      onClick={() => {
                        void copyHostLabel();
                      }}
                      aria-label="复制主机标签"
                      title="复制主机标签"
                    >
                      <Icon name="i-copy" size="sm" />
                    </button>
                  </span>
                  <Badge variant="role">{roleLabel(project.role)}</Badge>
                </div>
              </div>
            </div>
            <div className="page-actions">
              {portalUrl ? (
                <a
                  className="btn"
                  href={portalUrl}
                  title={
                    latestLabel
                      ? undefined
                      : "尚未指定 latest，门户当前按不存在处理"
                  }
                >
                  <Icon name="i-external" size="sm" />
                  查看门户
                </a>
              ) : (
                <span
                  className="btn"
                  aria-disabled="true"
                  title="当前部署未配置门户父域名"
                >
                  <Icon name="i-external" size="sm" />
                  查看门户
                </span>
              )}
              {admin ? (
                <Button
                  variant="primary"
                  onClick={() => setNewVersionOpen(true)}
                >
                  <Icon name="i-plus" size="sm" />
                  新建版本
                </Button>
              ) : null}
            </div>
          </div>

          {error ? (
            <div
              className="banner banner-warn"
              role="alert"
              style={{ marginBottom: 18 }}
            >
              <Icon name="i-alert" />
              <div className="grow">{error}</div>
            </div>
          ) : null}

          <Tabs
            items={tabs}
            value={activeTab}
            onChange={handleTabChange}
            ariaLabel="项目设置"
          />
        </main>
      </WorkspaceShell>

      {admin ? (
        <NewVersionDialog
          projectId={projectId}
          open={newVersionOpen}
          onClose={() => setNewVersionOpen(false)}
          onCreated={handleVersionCreated}
          onUnauthorized={handleUnauthorized}
        />
      ) : null}

      <ConfirmDialog
        open={confirmMember !== null}
        title="移除成员"
        description={
          confirmMember
            ? `确定移除 ${confirmMember.displayName}？对方会立刻离开这个组织。`
            : ""
        }
        confirmLabel="移除"
        danger
        busy={removeBusy}
        error={removeError}
        onConfirm={() => {
          if (confirmMember) void removeMember(confirmMember);
        }}
        onClose={() => {
          if (removeBusy) return;
          setConfirmMember(null);
          setRemoveError("");
        }}
      />
    </>
  );
}

function VersionsTab({
  project,
  admin,
  onMakeLatest,
}: {
  project: ProjectDetail;
  admin: boolean;
  onMakeLatest: (version: VersionState) => void;
}) {
  const latestVersion = project.versions.find((version) => version.latest);
  const latestLabel = latestVersion?.label ?? null;

  return (
    <>
      <div className="banner" style={{ marginBottom: 18 }}>
        <Icon name="i-info" style={{ color: "var(--muted)" }} />
        <div className="grow">
          发布只提升目标版本的内容与规格；新版本发布后，
          <strong>latest 不会自动切换</strong>。
          {latestLabel ? (
            <>
              {" "}
              门户 <span className="mono">{project.hostLabel}</span> 当前指向{" "}
              <strong>{latestLabel}</strong>。
            </>
          ) : (
            <>
              {" "}
              当前<strong>未指定 latest</strong>，门户按不存在处理。
            </>
          )}
        </div>
      </div>

      {project.versions.length === 0 ? (
        <div className="result-empty">
          <Icon name="i-layers" />
          <strong>还没有版本</strong>
          {admin ? "点击右上角「新建版本」创建第一个版本。" : "还没有版本。"}
        </div>
      ) : (
        <div className="card card-flush">
          <div className="version-list">
            {project.versions.map((version) => (
              <div key={version.id} className="version-row">
                <span
                  className="version-badge"
                  title={version.label}
                  style={
                    version.label.length > 6 ? { fontSize: "11px" } : undefined
                  }
                >
                  {version.label}
                </span>
                <div className="version-info">
                  <div className="version-title">
                    版本 {version.label}
                    {version.published ? (
                      <Badge variant="published">已发布</Badge>
                    ) : (
                      <Badge variant="draft">未发布</Badge>
                    )}
                    {version.latest ? (
                      <Badge variant="latest">latest</Badge>
                    ) : null}
                  </div>
                  {version.publishedAt ? (
                    <div className="version-meta">
                      <span>发布于 {formatDateTime(version.publishedAt)}</span>
                    </div>
                  ) : null}
                </div>
                <div className="version-actions">
                  {admin && version.published && !version.latest ? (
                    <Button
                      variant="ghost"
                      size="sm"
                      onClick={() => {
                        onMakeLatest(version);
                      }}
                    >
                      设为 latest
                    </Button>
                  ) : null}
                  <Link
                    className={buttonClassName({ size: "sm" })}
                    href={`/projects/${project.id}/versions/${version.id}`}
                  >
                    打开版本
                    <Icon name="i-arrow-right" size="sm" />
                  </Link>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      <p className="muted" style={{ fontSize: "12.5px", marginTop: 12 }}>
        只有已发布的版本可以设为 latest。没有指定 latest，或该版本没有已发布且公开的内容时，门户按不存在处理。
      </p>
    </>
  );
}

function AppearanceTab({
  project,
  projectId,
  onSaved,
  onUnauthorized,
}: {
  project: ProjectDetail;
  projectId: string;
  onSaved: (next: PortalConfig) => void;
  onUnauthorized: () => void;
}) {
  const { toast } = useToast();
  const [displayName, setDisplayName] = useState(project.displayName);
  const [primaryColor, setPrimaryColor] = useState(project.primaryColor ?? "");
  const [logoAttachmentId, setLogoAttachmentId] = useState<string | null>(
    project.logoAttachmentId,
  );
  const [previewColor, setPreviewColor] = useState<string | null>(() =>
    project.primaryColor && isHexColor(project.primaryColor)
      ? project.primaryColor.trim().toLowerCase()
      : null,
  );
  const [portalError, setPortalError] = useState("");
  const [portalNotice, setPortalNotice] = useState("");
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const nameForPreview = displayName.trim() || "门户";
  const latestVersion = project.versions.find((version) => version.latest);
  const latestLabel = latestVersion?.label ?? null;
  const previewStyle = previewColor
    ? ({ "--preview-primary": previewColor } as CSSProperties)
    : undefined;
  const pickerValue = isHexColor(primaryColor)
    ? primaryColor.trim().toLowerCase()
    : previewColor ?? PRESET_COLORS[0].hex;

  function handlePrimaryInput(value: string) {
    setPrimaryColor(value);
    const trimmed = value.trim();
    if (!trimmed) {
      setPreviewColor(null);
    } else if (isHexColor(trimmed)) {
      setPreviewColor(trimmed.toLowerCase());
    }
  }

  function chooseSwatch(color: string) {
    setPrimaryColor(color);
    setPreviewColor(color.toLowerCase());
  }

  function removeLogo() {
    setPortalError("");
    setLogoAttachmentId(null);
    setPortalNotice("已移除 Logo，保存门户外观后生效。");
  }

  function resetAppearance() {
    setDisplayName(project.displayName);
    setPrimaryColor(project.primaryColor ?? "");
    setLogoAttachmentId(project.logoAttachmentId);
    setPreviewColor(
      project.primaryColor && isHexColor(project.primaryColor)
        ? project.primaryColor.trim().toLowerCase()
        : null,
    );
    setPortalError("");
    setPortalNotice("");
  }

  async function uploadLogo(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setPortalError("");
    setPortalNotice("");
    setUploading(true);
    const body = new FormData();
    body.set("projectId", projectId);
    body.set("file", file);
    try {
      const uploaded = await api<UploadedAttachment>("/api/attachments", {
        method: "POST",
        body,
      });
      setLogoAttachmentId(uploaded.id);
      setPortalNotice("Logo 已上传。保存门户外观后生效。");
      toast("Logo 已上传，保存门户外观后生效。");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setPortalError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有上传 Logo",
      );
    } finally {
      setUploading(false);
    }
  }

  async function savePortal(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPortalError("");
    setPortalNotice("");
    setSaving(true);
    try {
      const next = await api<PortalConfig>(
        `/api/projects/${projectId}/portal`,
        {
          method: "PUT",
          body: JSON.stringify({
            displayName,
            logoAttachmentId,
            primaryColor: primaryColor.trim() || null,
          }),
        },
      );
      setDisplayName(next.displayName);
      setPrimaryColor(next.primaryColor ?? "");
      setLogoAttachmentId(next.logoAttachmentId);
      setPreviewColor(
        next.primaryColor && isHexColor(next.primaryColor)
          ? next.primaryColor.trim().toLowerCase()
          : null,
      );
      onSaved(next);
      setPortalNotice("门户外观已保存。");
      toast("门户外观已保存。");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setPortalError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有保存门户外观",
      );
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="appearance-grid" style={previewStyle}>
      <form className="card card-pad form-stack" onSubmit={savePortal}>
        <div>
          <h2
            style={{
              fontFamily: "var(--font-serif)",
              fontWeight: 500,
              fontSize: 23,
            }}
          >
            门户外观
          </h2>
          <p className="muted" style={{ fontSize: 13, marginTop: 4 }}>
            仅影响公开门户的品牌展示。导航、正文与可见性由版本发布决定。
          </p>
        </div>

        <Field
          label="门户项目名"
          htmlFor="portal-name"
          required
          hint="显示在门户左上角与浏览器标题中。"
        >
          <input
            id="portal-name"
            className="input"
            type="text"
            value={displayName}
            onChange={(event) => setDisplayName(event.target.value)}
            maxLength={80}
            required
          />
        </Field>

        <div className="field">
          <span className="field-label">主色</span>
          <div className="swatches" role="group" aria-label="预设主色">
            {PRESET_COLORS.map((preset) => (
              <button
                key={preset.hex}
                className="swatch"
                type="button"
                style={{ background: preset.hex }}
                aria-label={`${preset.name} ${preset.hex}`}
                aria-pressed={
                  primaryColor.trim().toLowerCase() === preset.hex
                }
                onClick={() => chooseSwatch(preset.hex)}
              />
            ))}
          </div>
          <div
            style={{
              display: "flex",
              gap: 10,
              alignItems: "center",
              marginTop: 10,
              flexWrap: "wrap",
            }}
          >
            <input
              type="color"
              value={pickerValue}
              onChange={(event) => {
                const value = event.target.value;
                setPrimaryColor(value);
                setPreviewColor(value.toLowerCase());
              }}
              aria-label="选择主色"
              style={{
                width: 42,
                height: 40,
                padding: 2,
                border: "1px solid var(--line-strong)",
                borderRadius: 9,
                background: "var(--surface-raised)",
                cursor: "pointer",
              }}
            />
            <input
              className="input mono"
              type="text"
              value={primaryColor}
              onChange={(event) => handlePrimaryInput(event.target.value)}
              placeholder="#1c1917"
              pattern="^#[0-9A-Fa-f]{6}$"
              maxLength={7}
              aria-label="主色十六进制值"
              style={{ maxWidth: 150 }}
            />
            <span className="field-hint" style={{ flex: 1 }}>
              留空则使用默认墨色。支持任意十六进制色值。
            </span>
          </div>
        </div>

        <div className="field">
          <span className="field-label">Logo</span>
          <div className="logo-drop">
            <span className="logo-preview">
              {logoAttachmentId ? (
                <img
                  src={`/api/attachments/${logoAttachmentId}`}
                  alt="当前 Logo"
                  style={{
                    width: "100%",
                    height: "100%",
                    objectFit: "cover",
                    borderRadius: "inherit",
                  }}
                />
              ) : (
                initialOf(nameForPreview, "门")
              )}
            </span>
            <div className="logo-drop-text">
              <strong>门户 Logo</strong>
              <div className="sub">
                上传后保存门户外观，公开门户即按新 Logo 展示。
              </div>
            </div>
            <input
              ref={fileInputRef}
              type="file"
              accept="image/*"
              onChange={uploadLogo}
              style={{ display: "none" }}
              tabIndex={-1}
              aria-hidden="true"
            />
            <Button
              size="sm"
              onClick={() => fileInputRef.current?.click()}
              disabled={uploading || saving}
            >
              <Icon name="i-upload" size="sm" />
              {uploading ? "上传中…" : logoAttachmentId ? "更换" : "上传"}
            </Button>
            {logoAttachmentId ? (
              <Button
                variant="ghost"
                size="sm"
                onClick={removeLogo}
                disabled={uploading || saving}
              >
                移除
              </Button>
            ) : null}
          </div>
          <span className="field-hint">
            Logo 必须是本组织的附件；公开门户只读取已发布且公开页面的引用。
          </span>
        </div>

        {portalError ? (
          <div className="banner banner-warn" role="alert">
            <Icon name="i-alert" size="sm" />
            <div className="grow">{portalError}</div>
          </div>
        ) : null}
        {portalNotice ? (
          <div className="banner banner-success" role="status">
            <Icon name="i-check-circle" size="sm" />
            <div className="grow">{portalNotice}</div>
          </div>
        ) : null}

        <div
          style={{
            display: "flex",
            alignItems: "center",
            gap: 10,
            flexWrap: "wrap",
          }}
        >
          <Button type="submit" variant="primary" disabled={saving}>
            {saving ? "保存中…" : "保存门户外观"}
          </Button>
          <Button
            variant="ghost"
            onClick={resetAppearance}
            disabled={saving || uploading}
          >
            恢复原值
          </Button>
        </div>
      </form>

      <div
        className="browser"
        aria-label="门户外观实时预览"
        role="group"
      >
        <div className="browser-bar">
          <span className="browser-dots">
            <span />
            <span />
            <span />
          </span>
          <span className="browser-url">{project.hostLabel}</span>
        </div>
        <div className="mini-portal">
          <div className="mini-head">
            <span className="mini-logo">
              {logoAttachmentId ? (
                <img
                  src={`/api/attachments/${logoAttachmentId}`}
                  alt=""
                  style={{
                    width: "100%",
                    height: "100%",
                    objectFit: "cover",
                    borderRadius: "inherit",
                  }}
                />
              ) : (
                initialOf(nameForPreview, "门")
              )}
            </span>
            <span className="mini-brand">{nameForPreview}</span>
            <span className="mini-version">
              {latestLabel ? `${latestLabel} ▾` : "未指定 ▾"}
            </span>
          </div>
          <div className="mini-body">
            <div className="mini-nav">
              <span className="nl active" />
              <span className="nl" />
              <span className="nl short" />
              <span className="nl" />
              <span className="nl short" />
            </div>
            <div className="mini-art">
              <span className="badge-line">指南</span>
              <h4>快速开始</h4>
              <div className="lead" />
              <div className="ln" />
              <div className="ln" />
              <div className="ln w70" />
              <div className="ln" />
              <div className="ln w70" />
              <div className="mini-code">
                <span />
                <span />
                <span />
              </div>
              <div className="ln" style={{ marginTop: 12, width: "40%" }} />
              <div className="mp-link" style={{ marginTop: 8 }}>
                查看 API 参考 →
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}

function NewVersionDialog({
  projectId,
  open,
  onClose,
  onCreated,
  onUnauthorized,
}: {
  projectId: string;
  open: boolean;
  onClose: () => void;
  onCreated: (version: VersionState) => void;
  onUnauthorized: () => void;
}) {
  const [label, setLabel] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  function handleClose() {
    if (busy) return;
    setError("");
    setLabel("");
    onClose();
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    if (!label.trim()) {
      setError("请填写版本标签。");
      inputRef.current?.focus();
      return;
    }
    setBusy(true);
    try {
      const version = await api<VersionState>(
        `/api/projects/${projectId}/versions`,
        {
          method: "POST",
          body: JSON.stringify({ label }),
        },
      );
      setLabel("");
      onCreated(version);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有建成版本",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="新建版本"
      subtitle="版本是产品版本（如 v2.2）。每个版本的正文、导航与规格互不影响。"
      initialFocusRef={inputRef}
      closeOnBackdrop={!busy}
      showCloseButton={!busy}
      form={{ onSubmit: submit, noValidate: true }}
      footer={
        <>
          <Button disabled={busy} onClick={handleClose}>
            取消
          </Button>
          <Button type="submit" variant="primary" disabled={busy}>
            {busy ? "创建中…" : "创建版本"}
          </Button>
        </>
      }
    >
      <Field
        label="版本标签"
        htmlFor="new-version-label"
        required
        hint="标签创建后不能修改。新版本从空白草稿开始，不会自动复制其它版本的内容。"
      >
        <input
          ref={inputRef}
          id="new-version-label"
          className="input mono"
          name="label"
          type="text"
          value={label}
          onChange={(event) => setLabel(event.target.value)}
          placeholder="v2.2"
          required
          maxLength={20}
        />
      </Field>
      <div className="banner" style={{ background: "var(--surface-sunken)" }}>
        <Icon
          name="i-info"
          size="sm"
          style={{ color: "var(--muted)", marginTop: 2 }}
        />
        <div className="grow">
          创建后，「latest」仍然指向当前版本，直到你手动切换。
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