"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { HealthStatus } from "@/app/health-status";
import { api, ApiError } from "@/lib/api";
import type { Invitation, InvitationPreview, Member, ProjectSummary, Session } from "@/lib/types";
import { canManageMembers, roleLabel } from "@/lib/types";
import { PortalScreen } from "./portal-screen";

export function WorkspaceHome() {
  const [surface, setSurface] = useState<"loading" | "workspace" | "portal">("loading");

  useEffect(() => {
    api<{ surface: string }>("/api/surface")
      .then((body) => setSurface(body.surface === "workspace" ? "workspace" : "portal"))
      .catch(() => setSurface("portal"));
  }, []);

  if (surface === "loading") return <main className="shell">正在打开…</main>;
  if (surface === "portal") return <PortalScreen />;
  return <Workspace />;
}

function Workspace() {
  const [session, setSession] = useState<Session | null | undefined>(undefined);
  const [invitationId, setInvitationId] = useState<string | null | undefined>(undefined);
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [members, setMembers] = useState<Member[]>([]);
  const [mode, setMode] = useState<"register" | "login">("register");
  const [error, setError] = useState("");

  async function enter(next: Session) {
    setSession(next);
    setProjects(await api<ProjectSummary[]>("/api/projects"));
    setMembers(await api<Member[]>("/api/members"));
    setError("");
  }

  useEffect(() => {
    const id = new URLSearchParams(window.location.search).get("invitation");
    setInvitationId(id);
    api<Session>("/api/me")
      .then((next) => enter(next))
      .catch(() => setSession(null));
  }, []);

  if (session === undefined || invitationId === undefined) {
    return <main className="shell">正在打开…</main>;
  }
  if (session === null && invitationId) {
    return (
      <JoinForm
        invitationId={invitationId}
        onDone={enter}
      />
    );
  }
  if (session === null) {
    return (
      <main className="shell">
        <h1>Faircopy</h1>
        <div className="tabs">
          <button type="button" aria-pressed={mode === "register"} onClick={() => setMode("register")}>
            注册
          </button>
          <button type="button" aria-pressed={mode === "login"} onClick={() => setMode("login")}>
            登录
          </button>
        </div>
        <AuthForm
          mode={mode}
          onDone={enter}
          onError={setError}
        />
        {error ? <p className="error">{error}</p> : null}
        <HealthStatus />
      </main>
    );
  }

  async function switchOrganization(organizationId: string) {
    setError("");
    try {
      const next = await api<Session>("/api/session/organization", {
        method: "POST",
        body: JSON.stringify({ organizationId }),
      });
      await enter(next);
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有切换组织");
    }
  }

  async function transfer(member: Member) {
    if (!window.confirm(`确定把所有权转让给 ${member.displayName}？你将成为组织管理员。`)) return;
    setError("");
    try {
      await api("/api/organization/owner", {
        method: "POST",
        body: JSON.stringify({ userId: member.userId }),
      });
      await enter(await api<Session>("/api/me"));
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有转让");
    }
  }

  async function remove(member: Member) {
    if (!window.confirm(`确定移除 ${member.displayName}？对方会立刻离开这个组织。`)) return;
    setError("");
    try {
      await api(`/api/members/${member.userId}`, { method: "DELETE" });
      await enter(await api<Session>("/api/me"));
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        setSession(null);
        return;
      }
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有移除");
    }
  }

  return (
    <main className="shell">
      <header className="topbar">
        <div>
          <strong>Faircopy</strong>
          <div className="muted">
            {session.organizationName} · {roleLabel(session.orgRole)}
          </div>
        </div>
        <div className="row">
          {session.organizations.length > 1 ? (
            <label>
              组织
              <select
                aria-label="组织"
                value={session.organizationId}
                onChange={(event) => switchOrganization(event.target.value)}
              >
                {session.organizations.map((organization) => (
                  <option key={organization.id} value={organization.id}>
                    {organization.name} · {roleLabel(organization.role)}
                  </option>
                ))}
              </select>
            </label>
          ) : null}
          <button
            type="button"
            onClick={async () => {
              await api("/api/logout", { method: "POST" });
              setSession(null);
              setProjects([]);
              setMembers([]);
            }}
          >
            退出
          </button>
        </div>
      </header>
      <h1>项目</h1>
      {canManageMembers(session.orgRole) ? (
        <CreateProject onCreated={(project) => setProjects((current) => [...current, project])} />
      ) : null}
      <ul className="list">
        {projects.map((project) => (
          <li key={project.id}>
            <Link href={`/projects/${project.id}`}>
              {project.displayName}
              <span className="muted">
                {" "}
                · {project.hostLabel} · {roleLabel(project.role)}
                {project.latestVersionLabel ? ` · latest ${project.latestVersionLabel}` : ""}
              </span>
            </Link>
          </li>
        ))}
      </ul>
      <h2>成员</h2>
      {canManageMembers(session.orgRole) ? (
        <InviteForm
          onInvited={async () => {
            setMembers(await api<Member[]>("/api/members"));
          }}
        />
      ) : null}
      {error ? <p className="error">{error}</p> : null}
      <ul className="list">
        {members.map((member) => (
          <li key={member.userId} className="row">
            <span>
              {member.displayName}
              <span className="muted">
                {" "}
                · {member.email} · {roleLabel(member.orgRole)}
              </span>
            </span>
            {session.orgRole === "owner" && member.orgRole !== "owner" ? (
              <button type="button" onClick={() => transfer(member)}>
                转让所有权
              </button>
            ) : null}
            {canManageMembers(session.orgRole) && member.orgRole !== "owner" ? (
              <button type="button" onClick={() => remove(member)}>
                移除
              </button>
            ) : null}
          </li>
        ))}
      </ul>
    </main>
  );
}

function AuthForm({
  mode,
  onDone,
  onError,
}: {
  mode: "register" | "login";
  onDone: (session: Session) => Promise<void>;
  onError: (message: string) => void;
}) {
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    onError("");
    try {
      const session =
        mode === "register"
          ? await api<Session>("/api/register", {
              method: "POST",
              body: JSON.stringify({
                email: form.get("email"),
                password: form.get("password"),
                displayName: form.get("displayName"),
                organizationName: form.get("organizationName"),
              }),
            })
          : await api<Session>("/api/login", {
              method: "POST",
              body: JSON.stringify({
                email: form.get("email"),
                password: form.get("password"),
              }),
            });
      await onDone(session);
    } catch (error) {
      onError(error instanceof ApiError && error.message ? error.message : "邮箱或密码不正确");
    }
  }

  return (
    <form className="stack" onSubmit={submit}>
      <label>
        邮箱
        <input name="email" type="email" autoComplete="email" required />
      </label>
      <label>
        密码
        <input name="password" type="password" autoComplete="current-password" required minLength={8} />
      </label>
      {mode === "register" ? (
        <>
          <label>
            显示名
            <input name="displayName" type="text" required />
          </label>
          <label>
            组织名称
            <input name="organizationName" type="text" required />
          </label>
        </>
      ) : null}
      <button type="submit">{mode === "register" ? "注册并进入" : "登录"}</button>
    </form>
  );
}

function JoinForm({
  invitationId,
  onDone,
}: {
  invitationId: string;
  onDone: (session: Session) => Promise<void>;
}) {
  const [preview, setPreview] = useState<InvitationPreview | null>(null);
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    api<InvitationPreview>(`/api/invitations/${invitationId}`)
      .then(setPreview)
      .catch((caught: unknown) => {
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setError("没有打开邀请");
      });
  }, [invitationId]);

  if (missing) {
    return (
      <main className="missing">
        <h1>找不到这份邀请</h1>
      </main>
    );
  }
  if (!preview) return <main className="shell">{error || "正在打开…"}</main>;

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    setError("");
    try {
      const session = await api<Session>("/api/register", {
        method: "POST",
        body: JSON.stringify({
          invitationId,
          password: form.get("password"),
          displayName: form.get("displayName"),
        }),
      });
      await onDone(session);
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有加入");
    }
  }

  return (
    <main className="shell">
      <h1>加入 {preview.organizationName}</h1>
      <p className="muted">邮箱 {preview.email}。注册后进入这个组织，不会另建组织。</p>
      <form className="stack" onSubmit={submit}>
        <label>
          显示名
          <input name="displayName" type="text" required />
        </label>
        <label>
          密码
          <input name="password" type="password" autoComplete="new-password" required minLength={8} />
        </label>
        {error ? <p className="error">{error}</p> : null}
        <button type="submit">注册并加入</button>
      </form>
      <p>
        <a href="/">已有账号？登录后切换组织</a>
      </p>
    </main>
  );
}

function InviteForm({ onInvited }: { onInvited: () => Promise<void> }) {
  const [error, setError] = useState("");
  const [link, setLink] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setError("");
    setLink("");
    try {
      const invitation = await api<Invitation>("/api/invitations", {
        method: "POST",
        body: JSON.stringify({ email: form.get("email") }),
      });
      formElement.reset();
      if (!invitation.joined) {
        setLink(`${window.location.origin}/?invitation=${invitation.id}`);
      }
      await onInvited();
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有发出邀请");
    }
  }

  return (
    <form className="stack" onSubmit={submit}>
      <label>
        邀请邮箱
        <input name="email" type="email" required />
      </label>
      {error ? <p className="error">{error}</p> : null}
      {link ? (
        <p>
          对方还没有账号。注册链接 <a href={link}>{link}</a>
        </p>
      ) : null}
      <button type="submit">邀请</button>
    </form>
  );
}

function CreateProject({ onCreated }: { onCreated: (project: ProjectSummary) => void }) {
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const form = new FormData(formElement);
    setError("");
    try {
      const project = await api<ProjectSummary>("/api/projects", {
        method: "POST",
        body: JSON.stringify({
          name: form.get("name"),
          hostLabel: form.get("hostLabel"),
        }),
      });
      formElement.reset();
      onCreated(project);
    } catch (caught) {
      setError(caught instanceof ApiError && caught.message ? caught.message : "没有建成项目");
    }
  }

  return (
    <form className="stack" onSubmit={submit}>
      <label>
        项目名称
        <input name="name" type="text" required />
      </label>
      <label>
        主机标签
        <input name="hostLabel" type="text" required pattern="[A-Za-z0-9-]+" />
      </label>
      <p className="muted">主机标签创建后不能修改。</p>
      {error ? <p className="error">{error}</p> : null}
      <button type="submit">创建项目</button>
    </form>
  );
}
