"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import type { ChangeEvent } from "react";
import { api, ApiError } from "@/lib/api";
import type {
  Member,
  PortalConfig,
  ProjectDetail,
  Session,
  UploadedAttachment,
  VersionState,
} from "@/lib/types";
import { canAssignProjectRoles, canManageMembers, isAdmin, roleLabel } from "@/lib/types";
import { Missing } from "./missing";
import { ProjectSearch } from "./project-search";

export function ProjectScreen({ projectId }: { projectId: string }) {
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [session, setSession] = useState<Session | null>(null);
  const [members, setMembers] = useState<Member[]>([]);
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [primaryColor, setPrimaryColor] = useState("");
  const [logoAttachmentId, setLogoAttachmentId] = useState<string | null>(null);
  const [portalError, setPortalError] = useState("");
  const [portalNotice, setPortalNotice] = useState("");

  useEffect(() => {
    Promise.all([
      api<ProjectDetail>(`/api/projects/${projectId}`),
      api<Session>("/api/me"),
      api<Member[]>(`/api/projects/${projectId}/members`),
    ])
      .then(([nextProject, nextSession, nextMembers]) => {
        setProject(nextProject);
        setSession(nextSession);
        setMembers(nextMembers);
        setDisplayName(nextProject.displayName);
        setPrimaryColor(nextProject.primaryColor ?? "");
        setLogoAttachmentId(nextProject.logoAttachmentId);
      })
      .catch((caught: unknown) => {
        if (caught instanceof ApiError && caught.status === 401) {
          window.location.assign("/");
          return;
        }
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setError("没有打开项目");
      });
  }, [projectId]);

  if (missing) return <Missing />;
  if (!project || !session) return <main className="shell">{error || "正在打开…"}</main>;

  const signedIn = session;
  const assignRoles = canAssignProjectRoles(signedIn.orgRole, project.role);
  const manageMembers = canManageMembers(signedIn.orgRole);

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
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有改项目角色");
    }
  }

  async function removeMember(member: Member) {
    if (!window.confirm(`确定移除 ${member.displayName}？对方会立刻离开这个组织。`)) return;
    setError("");
    try {
      await api(`/api/members/${member.userId}`, { method: "DELETE" });
      if (member.email === signedIn.email) {
        window.location.assign("/");
        return;
      }
      setMembers((current) => current.filter((item) => item.userId !== member.userId));
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        window.location.assign("/");
        return;
      }
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有移除");
    }
  }

  async function addVersion(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setError("");
    try {
      const version = await api<VersionState>(`/api/projects/${projectId}/versions`, {
        method: "POST",
        body: JSON.stringify({ label: form.get("label") }),
      });
      formElement.reset();
      setProject((current) =>
        current ? { ...current, versions: [...current.versions, version] } : current,
      );
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有建成版本");
    }
  }

  async function savePortal(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setPortalError("");
    setPortalNotice("");
    try {
      const next = await api<PortalConfig>(`/api/projects/${projectId}/portal`, {
        method: "PUT",
        body: JSON.stringify({
          displayName,
          logoAttachmentId,
          primaryColor: primaryColor.trim() || null,
        }),
      });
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
      setPrimaryColor(next.primaryColor ?? "");
      setLogoAttachmentId(next.logoAttachmentId);
      setPortalNotice("门户外观已保存。");
    } catch (caught) {
      setPortalError(
        caught instanceof ApiError && caught.message ? caught.message : "没有保存门户外观",
      );
    }
  }

  async function uploadLogo(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    setPortalError("");
    setPortalNotice("");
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
    } catch (caught) {
      setPortalError(
        caught instanceof ApiError && caught.message ? caught.message : "没有上传 Logo",
      );
    }
  }

  async function makeLatest(versionId: string) {
    setError("");
    try {
      await api(`/api/projects/${projectId}/latest`, {
        method: "POST",
        body: JSON.stringify({ versionId }),
      });
      setProject((current) =>
        current
          ? {
              ...current,
              versions: current.versions.map((version) => ({
                ...version,
                latest: version.id === versionId,
              })),
            }
          : current,
      );
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有设成 latest");
    }
  }

  return (
    <main className="shell">
      <p>
        <Link href="/">返回项目</Link>
      </p>
      <h1>{project.displayName}</h1>
      <p className="muted">
        主机标签 {project.hostLabel}，创建后不能修改。你的角色是 {roleLabel(project.role)}。
      </p>
      <ProjectSearch projectId={projectId} />
      {isAdmin(project.role) ? (
        <section className="stack">
          <h2>门户外观</h2>
          <form className="stack" onSubmit={savePortal}>
            <label>
              门户项目名
              <input
                value={displayName}
                onChange={(event) => setDisplayName(event.target.value)}
                required
                maxLength={80}
              />
            </label>
            <label>
              主色
              <input
                value={primaryColor}
                onChange={(event) => setPrimaryColor(event.target.value)}
                placeholder="#1c1917"
                pattern="^#[0-9A-Fa-f]{6}$"
              />
            </label>
            <label>
              Logo
              <input type="file" accept="image/*" onChange={uploadLogo} />
            </label>
            {logoAttachmentId ? (
              <div className="row">
                <img
                  className="portal-logo"
                  src={`/api/attachments/${logoAttachmentId}`}
                  alt="当前 Logo"
                />
                <button type="button" onClick={() => setLogoAttachmentId(null)}>
                  移除 Logo
                </button>
              </div>
            ) : null}
            {portalError ? <p className="error">{portalError}</p> : null}
            {portalNotice ? <p>{portalNotice}</p> : null}
            <button type="submit">保存门户外观</button>
          </form>
          <p className="muted">主色留空则用默认色；Logo 必须是本组织的附件。</p>
        </section>
      ) : null}
      {isAdmin(project.role) ? (
        <form className="stack" onSubmit={addVersion}>
          <label>
            版本标签
            <input name="label" type="text" required placeholder="v1" />
          </label>
          <button type="submit">创建版本</button>
        </form>
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      <ul className="list">
        {project.versions.map((version) => (
          <li key={version.id} className="row">
            <Link href={`/projects/${project.id}/versions/${version.id}`}>{version.label}</Link>
            {version.published ? <span className="muted">已发布</span> : <span className="muted">未发布</span>}
            {version.latest ? <span className="muted">latest</span> : null}
            {isAdmin(project.role) && version.published && !version.latest ? (
              <button type="button" onClick={() => makeLatest(version.id)}>
                设为 latest
              </button>
            ) : null}
          </li>
        ))}
      </ul>
      <p className="muted">发布不会自动切换 latest。未指定 latest 时，门户上看不到这个项目。</p>
      <h2>成员</h2>
      <ul className="list">
        {members.map((member) => (
          <li key={member.userId} className="row">
            <span>
              {member.displayName}
              <span className="muted">
                {" "}
                · {member.email} · {roleLabel(member.orgRole)}
                {member.projectRole ? ` · ${roleLabel(member.projectRole)}` : " · 内部读者"}
              </span>
            </span>
            {assignRoles ? (
              <select
                aria-label={`${member.displayName}的项目角色`}
                value={member.projectRole ?? "reader"}
                onChange={(event) => assignRole(member.userId, event.target.value)}
              >
                <option value="reader">内部读者</option>
                <option value="editor">编辑者</option>
                <option value="project_admin">项目管理员</option>
              </select>
            ) : null}
            {manageMembers && member.orgRole !== "owner" ? (
              <button type="button" onClick={() => removeMember(member)}>
                移除
              </button>
            ) : null}
          </li>
        ))}
      </ul>
    </main>
  );
}
