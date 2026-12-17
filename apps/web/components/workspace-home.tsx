"use client";

import Link from "next/link";
import {
  useEffect,
  useRef,
  useState,
  type FormEvent,
  type KeyboardEvent,
  type ReactNode,
} from "react";
import { HealthStatus } from "@/app/health-status";
import { api, ApiError } from "@/lib/api";
import type {
  Invitation,
  InvitationPreview,
  Member,
  ProjectSummary,
  Session,
} from "@/lib/types";
import { canManageMembers, roleLabel } from "@/lib/types";
import { WorkspaceShell } from "./shell/workspace-shell";
import { PortalScreen } from "./portal-screen";
import { Missing } from "./missing";
import { Badge } from "./ui/badge";
import { BrandMark } from "./ui/brand-mark";
import { Button } from "./ui/button";
import { ConfirmDialog } from "./ui/confirm-dialog";
import { Field } from "./ui/field";
import { Icon } from "./ui/icon";
import { Avatar, ProjectMark } from "./ui/identity";
import { Modal } from "./ui/modal";
import { ThemeSwitch } from "./ui/theme-switch";
import { useToast } from "./ui/toast";

type AuthMode = "register" | "login";

type InviteResult =
  | { kind: "link"; email: string; link: string }
  | { kind: "joined"; email: string };

type ConfirmTarget = {
  kind: "transfer" | "remove";
  member: Member;
};

export function WorkspaceHome() {
  const [surface, setSurface] = useState<"loading" | "workspace" | "portal">(
    "loading",
  );

  useEffect(() => {
    api<{ surface: string }>("/api/surface")
      .then((body) =>
        setSurface(body.surface === "workspace" ? "workspace" : "portal"),
      )
      .catch(() => setSurface("portal"));
  }, []);

  if (surface === "loading") {
    return (
      <main className="page">
        <p className="muted">正在打开…</p>
      </main>
    );
  }
  if (surface === "portal") return <PortalScreen />;
  return <Workspace />;
}

function Workspace() {
  const { toast } = useToast();
  const [session, setSession] = useState<Session | null | undefined>(
    undefined,
  );
  const [invitationId, setInvitationId] = useState<string | null | undefined>(
    undefined,
  );
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [members, setMembers] = useState<Member[]>([]);
  const [error, setError] = useState("");
  const [createOpen, setCreateOpen] = useState(false);
  const [confirmTarget, setConfirmTarget] = useState<ConfirmTarget | null>(
    null,
  );
  const [confirmBusy, setConfirmBusy] = useState(false);
  const [confirmError, setConfirmError] = useState("");

  async function enter(next: Session) {
    const [nextProjects, nextMembers] = await Promise.all([
      api<ProjectSummary[]>("/api/projects"),
      api<Member[]>("/api/members"),
    ]);
    setProjects(nextProjects);
    setMembers(nextMembers);
    setSession(next);
    setError("");
    setInvitationId(null);
  }

  useEffect(() => {
    const id = new URLSearchParams(window.location.search).get("invitation");
    setInvitationId(id);
    api<Session>("/api/me")
      .then((next) => enter(next))
      .catch(() => setSession(null));
  }, []);

  useEffect(() => {
    if (!session) return;
    const scrollToMembers = () => {
      if (window.location.hash !== "#members") return;
      document.getElementById("members")?.scrollIntoView({ block: "start" });
    };
    scrollToMembers();
    window.addEventListener("hashchange", scrollToMembers);
    return () => window.removeEventListener("hashchange", scrollToMembers);
  }, [session, members.length]);

  function resetSignedOut() {
    setSession(null);
    setProjects([]);
    setMembers([]);
    setError("");
    setCreateOpen(false);
    setConfirmTarget(null);
    setConfirmError("");
    setInvitationId(null);
  }

  function onUnauthorized() {
    resetSignedOut();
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
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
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
    resetSignedOut();
  }

  async function reloadMembers() {
    try {
      setMembers(await api<Member[]>("/api/members"));
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      const message =
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有刷新成员";
      setError(message);
    }
  }

  function projectCreated(project: ProjectSummary) {
    setProjects((current) => [...current, project]);
    setCreateOpen(false);
    toast(`项目「${project.displayName}」已创建。`);
  }

  function askTransfer(member: Member) {
    setConfirmError("");
    setConfirmTarget({ kind: "transfer", member });
  }

  function askRemove(member: Member) {
    setConfirmError("");
    setConfirmTarget({ kind: "remove", member });
  }

  async function confirmAction() {
    if (!confirmTarget) return;
    const { kind, member } = confirmTarget;
    setConfirmBusy(true);
    setConfirmError("");
    setError("");
    try {
      if (kind === "transfer") {
        await api("/api/organization/owner", {
          method: "POST",
          body: JSON.stringify({ userId: member.userId }),
        });
        await enter(await api<Session>("/api/me"));
        toast(`所有权已转让给 ${member.displayName}。`);
      } else {
        await api(`/api/members/${member.userId}`, { method: "DELETE" });
        await enter(await api<Session>("/api/me"));
        toast(`已移除 ${member.displayName}。`);
      }
      setConfirmTarget(null);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      const fallback = kind === "transfer" ? "没有转让" : "没有移除";
      const message =
        caught instanceof ApiError && caught.message
          ? caught.message
          : fallback;
      setConfirmError(message);
      setError(message);
    } finally {
      setConfirmBusy(false);
    }
  }

  if (session === undefined || invitationId === undefined) {
    return (
      <main className="page">
        <p className="muted">正在打开…</p>
      </main>
    );
  }
  if (session === null && invitationId) {
    return <JoinScreen invitationId={invitationId} onDone={enter} />;
  }
  if (session === null) {
    return <AuthScreen onDone={enter} />;
  }

  const signedIn = session;
  const canManage = canManageMembers(signedIn.orgRole);

  return (
    <>
      <WorkspaceShell
        session={signedIn}
        projects={projects}
        members={members}
        breadcrumbs={[
          { label: signedIn.organizationName, href: "/" },
          { label: "项目" },
        ]}
        onSwitchOrganization={switchOrganization}
        onLogout={logout}
      >
        <main className="page" id="main">
          <div className="page-head">
            <div className="page-head-main">
              <div className="eyebrow">
                <Icon name="i-home" size="sm" />
                工作区
              </div>
              <h1 className="page-title">项目</h1>
              <p className="page-sub">
                {signedIn.organizationName}有 {projects.length} 个项目、
                {members.length} 位成员。选择项目继续编辑与发布，或新建一个公开文档门户。
              </p>
            </div>
            {canManage ? (
              <div className="page-actions">
                <Button
                  variant="primary"
                  onClick={() => setCreateOpen(true)}
                >
                  <Icon name="i-plus" size="sm" />
                  新建项目
                </Button>
              </div>
            ) : null}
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

          <section aria-label="项目列表">
            {projects.length > 0 ? (
              <div className="project-grid">
                {projects.map((project) => (
                  <Link
                    key={project.id}
                    className="project-card"
                    href={`/projects/${project.id}`}
                  >
                    <Badge variant="role">{roleLabel(project.role)}</Badge>
                    <div className="project-card-top">
                      <ProjectMark
                        name={project.displayName}
                        seed={project.id}
                      />
                      <div>
                        <div className="project-name">
                          {project.displayName}
                        </div>
                      </div>
                    </div>
                    <div>
                      <span className="project-host">
                        <Icon name="i-globe" size="sm" />
                        {project.hostLabel}
                      </span>
                    </div>
                    <div className="project-card-foot">
                      <span className="group">
                        {project.latestVersionLabel ? (
                          <Badge variant="latest">
                            latest {project.latestVersionLabel}
                          </Badge>
                        ) : (
                          <span className="muted">未指定 latest</span>
                        )}
                      </span>
                      <span className="project-arrow">
                        <Icon name="i-arrow-right" size="sm" />
                      </span>
                    </div>
                  </Link>
                ))}
              </div>
            ) : (
              <div className="result-empty">
                <Icon name="i-grid" />
                <strong>还没有项目</strong>
                {canManage
                  ? "点击「新建项目」创建第一个项目。"
                  : "请等待组织管理员创建项目。"}
              </div>
            )}
          </section>

          <section
            className="section"
            id="members"
            aria-labelledby="members-title"
          >
            <div className="section-head">
              <div>
                <h2 className="section-title" id="members-title">
                  成员 <span className="count">{members.length}</span>
                </h2>
                <p className="section-sub">
                  组织成员默认是内部读者；项目里的写权限与发布权限单独设置。
                </p>
              </div>
            </div>
            <div className={canManage ? "split-side" : undefined}>
              <div className="card card-flush">
                {members.length > 0 ? (
                  <div className="table-wrap">
                    <table className="table">
                      <thead>
                        <tr>
                          <th>成员</th>
                          <th>组织角色</th>
                          <th style={{ textAlign: "right" }}>操作</th>
                        </tr>
                      </thead>
                      <tbody>
                        {members.map((member) => {
                          const isSelf = member.email === signedIn.email;
                          const canTransfer =
                            signedIn.orgRole === "owner" &&
                            member.orgRole !== "owner";
                          const canRemove =
                            canManage && member.orgRole !== "owner";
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
                                    <div className="member-mail">
                                      {member.email}
                                    </div>
                                  </div>
                                </div>
                              </td>
                              <td>
                                <Badge variant="role">
                                  {roleLabel(member.orgRole)}
                                </Badge>
                              </td>
                              <td>
                                <div className="row-actions">
                                  {canTransfer ? (
                                    <Button
                                      variant="ghost"
                                      size="sm"
                                      onClick={() => askTransfer(member)}
                                    >
                                      转让所有权
                                    </Button>
                                  ) : null}
                                  {canRemove ? (
                                    <Button
                                      variant="ghost"
                                      size="sm"
                                      style={{ color: "var(--red)" }}
                                      onClick={() => askRemove(member)}
                                    >
                                      移除
                                    </Button>
                                  ) : null}
                                  {!canTransfer && !canRemove ? (
                                    <span
                                      className="muted"
                                      style={{ fontSize: "12.5px" }}
                                    >
                                      —
                                    </span>
                                  ) : null}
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
              {canManage ? (
                <div className="card card-pad invite-card">
                  <h3 style={{ fontSize: "15.5px", fontWeight: 600 }}>
                    邀请成员
                  </h3>
                  <p
                    className="muted"
                    style={{ fontSize: "13px", marginTop: 4 }}
                  >
                    已有账号的成员会直接加入；否则会生成注册链接，注册后加入组织。
                  </p>
                  <InviteForm
                    onInvited={reloadMembers}
                    onUnauthorized={onUnauthorized}
                  />
                  <p className="field-hint" style={{ marginTop: 12 }}>
                    被邀请人默认是内部读者。需要写权限时，在项目的成员页设为编辑者。
                  </p>
                </div>
              ) : null}
            </div>
          </section>
        </main>
      </WorkspaceShell>

      <CreateProjectDialog
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={projectCreated}
        onUnauthorized={onUnauthorized}
      />
      <ConfirmDialog
        open={confirmTarget !== null}
        title={confirmTarget?.kind === "transfer" ? "转让所有权" : "移除成员"}
        description={
          confirmTarget
            ? confirmTarget.kind === "transfer"
              ? `确定把所有权转让给 ${confirmTarget.member.displayName}？你将成为组织管理员。`
              : `确定移除 ${confirmTarget.member.displayName}？对方会立刻离开这个组织。`
            : ""
        }
        confirmLabel={
          confirmTarget?.kind === "transfer" ? "转让所有权" : "移除"
        }
        danger={confirmTarget?.kind === "remove"}
        busy={confirmBusy}
        error={confirmError}
        onConfirm={() => {
          void confirmAction();
        }}
        onClose={() => {
          if (confirmBusy) return;
          setConfirmTarget(null);
          setConfirmError("");
        }}
      />
    </>
  );
}

function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <>
      <a className="skip-link" href="#auth-form">
        跳到表单
      </a>
      <ThemeSwitch className="theme-switch-fixed" />
      <div className="auth">
        <aside className="auth-hero" aria-label="Faircopy 简介">
          <div className="auth-brand">
            <BrandMark />
            <span className="brand-word">
              Fair<em>copy</em>
            </span>
          </div>
          <div className="auth-hero-body">
            <h2 className="auth-quote">
              把 API 写成
              <br />
              <em>一本清楚的书。</em>
            </h2>
            <p className="auth-hero-sub">
              面向团队的 API 文档平台。草稿与发布快照彼此分离，每个版本互不影响，公开门户只呈现已经发布且公开的内容。
            </p>
            <div className="auth-points">
              <span className="auth-point">
                <Icon name="i-layers" />
                版本化发布
              </span>
              <span className="auth-point">
                <Icon name="i-braces" />
                OpenAPI 导入
              </span>
              <span className="auth-point">
                <Icon name="i-globe" />
                公开文档门户
              </span>
              <span className="auth-point">
                <Icon name="i-shield" />
                组织隔离
              </span>
            </div>
          </div>
          <div className="auth-hero-foot">
            <span>© 2026 Faircopy · 多租户文档平台</span>
            <div className="auth-health">
              <HealthStatus />
            </div>
          </div>
        </aside>
        <main className="auth-side">
          <div className="auth-card">{children}</div>
        </main>
      </div>
    </>
  );
}

function AuthScreen({
  onDone,
}: {
  onDone: (session: Session) => Promise<void>;
}) {
  const [mode, setMode] = useState<AuthMode>("register");
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const passwordRef = useRef<HTMLInputElement>(null);

  const isRegister = mode === "register";

  function switchMode(next: AuthMode) {
    setMode(next);
    setError("");
  }

  function handleTabKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
    event.preventDefault();
    const next: AuthMode = isRegister ? "login" : "register";
    switchMode(next);
    requestAnimationFrame(() => {
      document
        .getElementById(next === "register" ? "tab-register" : "tab-login")
        ?.focus();
    });
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    const form = new FormData(event.currentTarget);
    const email = String(form.get("email") ?? "");
    const password = String(form.get("password") ?? "");
    const displayName = String(form.get("displayName") ?? "");
    const organizationName = String(form.get("organizationName") ?? "");

    if (isRegister) {
      if (!displayName.trim()) {
        setError("请先填写显示名。");
        document.getElementById("auth-name")?.focus();
        return;
      }
      if (!organizationName.trim()) {
        setError("请先填写组织名称。");
        document.getElementById("auth-org")?.focus();
        return;
      }
    }
    if (!email.trim()) {
      setError("请先填写邮箱。");
      document.getElementById("auth-email")?.focus();
      return;
    }
    if (!password) {
      setError("请先填写密码。");
      passwordRef.current?.focus();
      return;
    }
    if (password.length < 8) {
      setError("密码至少需要 8 个字符。");
      passwordRef.current?.focus();
      return;
    }

    setSubmitting(true);
    try {
      const session = isRegister
        ? await api<Session>("/api/register", {
            method: "POST",
            body: JSON.stringify({
              email,
              password,
              displayName,
              organizationName,
            }),
          })
        : await api<Session>("/api/login", {
            method: "POST",
            body: JSON.stringify({ email, password }),
          });
      await onDone(session);
    } catch (caught) {
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : isRegister
            ? "没有完成注册"
            : "邮箱或密码不正确",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout>
      <div className="auth-mobile-brand">
        <BrandMark />
        <span className="brand-word">
          Fair<em>copy</em>
        </span>
      </div>
      <div className="auth-head">
        <h1>{isRegister ? "创建你的组织" : "欢迎回来"}</h1>
        <p>
          {isRegister
            ? "注册后你会成为组织拥有者，可以创建项目、邀请成员并发布文档。"
            : "登录后进入你的组织工作区，继续编辑与发布文档。"}
        </p>
      </div>
      <div
        className="auth-tabs"
        role="tablist"
        aria-label="注册或登录"
        onKeyDown={handleTabKeyDown}
      >
        <button
          type="button"
          role="tab"
          id="tab-register"
          aria-selected={isRegister}
          aria-controls="auth-form"
          tabIndex={isRegister ? 0 : -1}
          onClick={() => switchMode("register")}
        >
          注册
        </button>
        <button
          type="button"
          role="tab"
          id="tab-login"
          aria-selected={!isRegister}
          aria-controls="auth-form"
          tabIndex={!isRegister ? 0 : -1}
          onClick={() => switchMode("login")}
        >
          登录
        </button>
      </div>

      <form id="auth-form" className="auth-form" onSubmit={submit} noValidate>
        {isRegister ? (
          <>
            <Field label="显示名" htmlFor="auth-name" required>
              <input
                className="input"
                id="auth-name"
                name="displayName"
                type="text"
                autoComplete="name"
                placeholder="例如：林知远"
                required
              />
            </Field>
            <Field
              label="组织名称"
              htmlFor="auth-org"
              required
              hint="组织是团队与数据的边界。创建后你将成为拥有者。"
            >
              <input
                className="input"
                id="auth-org"
                name="organizationName"
                type="text"
                autoComplete="organization"
                placeholder="例如：云杉科技"
                required
              />
            </Field>
          </>
        ) : null}
        <Field label="邮箱" htmlFor="auth-email" required>
          <input
            className="input"
            id="auth-email"
            name="email"
            type="email"
            autoComplete="email"
            placeholder="you@example.com"
            required
          />
        </Field>
        <Field
          label="密码"
          htmlFor="auth-password"
          required
          hint={
            isRegister
              ? "至少 8 个字符。可以使用密码管理器生成并保存。"
              : undefined
          }
        >
          <div className="input-wrap">
            <input
              ref={passwordRef}
              className="input"
              id="auth-password"
              name="password"
              type={showPassword ? "text" : "password"}
              autoComplete={isRegister ? "new-password" : "current-password"}
              placeholder={isRegister ? "至少 8 个字符" : "输入密码"}
              minLength={8}
              required
            />
            <button
              type="button"
              className="input-action"
              aria-label={showPassword ? "隐藏密码" : "显示密码"}
              aria-pressed={showPassword}
              onClick={() => {
                setShowPassword((show) => !show);
                passwordRef.current?.focus();
              }}
            >
              <Icon name={showPassword ? "i-eye-off" : "i-eye"} />
            </button>
          </div>
        </Field>
        {error ? (
          <p className="field-error" role="alert">
            <Icon name="i-alert" size="sm" />
            <span>{error}</span>
          </p>
        ) : null}
        <Button type="submit" variant="primary" block disabled={submitting}>
          {isRegister ? "注册并进入 Faircopy" : "登录 Faircopy"}
        </Button>
      </form>

      {isRegister ? (
        <p className="auth-terms">
          继续即表示你同意 Faircopy 的服务条款与隐私政策。邮箱邀请的成员可通过邀请链接直接加入组织。
        </p>
      ) : null}

      <div className="auth-foot">
        <span>{isRegister ? "已有账号？" : "还没有账号？"}</span>
        <button
          type="button"
          className="link"
          style={{
            border: "none",
            background: "none",
            padding: 0,
            font: "inherit",
            cursor: "pointer",
          }}
          onClick={() => switchMode(isRegister ? "login" : "register")}
        >
          {isRegister ? "直接登录" : "创建一个组织"}
        </button>
      </div>
    </AuthLayout>
  );
}

function JoinScreen({
  invitationId,
  onDone,
}: {
  invitationId: string;
  onDone: (session: Session) => Promise<void>;
}) {
  const [preview, setPreview] = useState<InvitationPreview | null>(null);
  const [missing, setMissing] = useState(false);
  const [loadError, setLoadError] = useState("");
  const [error, setError] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const passwordRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    let live = true;
    api<InvitationPreview>(`/api/invitations/${invitationId}`)
      .then((next) => {
        if (live) setPreview(next);
      })
      .catch((caught: unknown) => {
        if (!live) return;
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setLoadError("没有打开邀请");
      });
    return () => {
      live = false;
    };
  }, [invitationId]);

  if (missing) return <Missing />;
  if (!preview) {
    return (
      <AuthLayout>
        <div className="auth-mobile-brand">
          <BrandMark />
          <span className="brand-word">
            Fair<em>copy</em>
          </span>
        </div>
        <div className="auth-head">
          <h1>{loadError ? "无法打开邀请" : "正在打开邀请…"}</h1>
          <p role={loadError ? "alert" : undefined}>
            {loadError || "正在读取邀请信息。"}
          </p>
        </div>
        <div className="auth-foot">
          <Link className="link" href="/">
            返回登录
          </Link>
        </div>
      </AuthLayout>
    );
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    const form = new FormData(event.currentTarget);
    const displayName = String(form.get("displayName") ?? "");
    const password = String(form.get("password") ?? "");
    if (!displayName.trim()) {
      setError("请先填写显示名。");
      document.getElementById("join-name")?.focus();
      return;
    }
    if (!password) {
      setError("请先填写密码。");
      passwordRef.current?.focus();
      return;
    }
    if (password.length < 8) {
      setError("密码至少需要 8 个字符。");
      passwordRef.current?.focus();
      return;
    }
    setSubmitting(true);
    try {
      const session = await api<Session>("/api/register", {
        method: "POST",
        body: JSON.stringify({
          invitationId,
          password,
          displayName,
        }),
      });
      await onDone(session);
    } catch (caught) {
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有加入",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <AuthLayout>
      <div className="auth-mobile-brand">
        <BrandMark />
        <span className="brand-word">
          Fair<em>copy</em>
        </span>
      </div>
      <div className="auth-head">
        <h1>加入 {preview.organizationName}</h1>
        <p>邮箱 {preview.email}。注册后进入这个组织，不会另建组织。</p>
      </div>
      <form id="auth-form" className="auth-form" onSubmit={submit} noValidate>
        <Field label="显示名" htmlFor="join-name" required>
          <input
            className="input"
            id="join-name"
            name="displayName"
            type="text"
            autoComplete="name"
            required
          />
        </Field>
        <Field
          label="密码"
          htmlFor="join-password"
          required
          hint="至少 8 个字符。"
        >
          <div className="input-wrap">
            <input
              ref={passwordRef}
              className="input"
              id="join-password"
              name="password"
              type={showPassword ? "text" : "password"}
              autoComplete="new-password"
              placeholder="至少 8 个字符"
              minLength={8}
              required
            />
            <button
              type="button"
              className="input-action"
              aria-label={showPassword ? "隐藏密码" : "显示密码"}
              aria-pressed={showPassword}
              onClick={() => {
                setShowPassword((show) => !show);
                passwordRef.current?.focus();
              }}
            >
              <Icon name={showPassword ? "i-eye-off" : "i-eye"} />
            </button>
          </div>
        </Field>
        {error ? (
          <p className="field-error" role="alert">
            <Icon name="i-alert" size="sm" />
            <span>{error}</span>
          </p>
        ) : null}
        <Button type="submit" variant="primary" block disabled={submitting}>
          {submitting ? "注册中…" : "注册并加入"}
        </Button>
      </form>
      <div className="auth-foot">
        <span>已有账号？</span>
        <Link className="link" href="/">
          登录后切换组织
        </Link>
      </div>
    </AuthLayout>
  );
}

function InviteForm({
  onInvited,
  onUnauthorized,
}: {
  onInvited: () => Promise<void>;
  onUnauthorized: () => void;
}) {
  const { toast } = useToast();
  const [email, setEmail] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState<InviteResult | null>(null);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    if (!email.trim()) {
      setError("请先填写邮箱地址。");
      document.getElementById("invite-email")?.focus();
      return;
    }
    setBusy(true);
    try {
      const invitation = await api<Invitation>("/api/invitations", {
        method: "POST",
        body: JSON.stringify({ email }),
      });
      setEmail("");
      if (invitation.joined) {
        setResult({ kind: "joined", email: invitation.email });
        toast(`已邀请 ${invitation.email}，对方已直接加入组织。`);
      } else {
        setResult({
          kind: "link",
          email: invitation.email,
          link: `${window.location.origin}/?invitation=${invitation.id}`,
        });
        toast(`邀请已发出 · ${invitation.email}`);
      }
      await onInvited();
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有发出邀请",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <form
        style={{ display: "grid", gap: 12, marginTop: 16 }}
        onSubmit={submit}
        noValidate
      >
        <Field label="邮箱地址" htmlFor="invite-email" required>
          <input
            className="input"
            id="invite-email"
            type="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder="teammate@example.com"
            required
          />
        </Field>
        {error ? (
          <p className="field-error" role="alert">
            <Icon name="i-alert" size="sm" />
            <span>{error}</span>
          </p>
        ) : null}
        <Button type="submit" variant="dark" block disabled={busy}>
          <Icon name="i-mail" size="sm" />
          {busy ? "邀请中…" : "发出邀请"}
        </Button>
      </form>
      {result?.kind === "link" ? (
        <div
          className="banner banner-info"
          role="status"
          style={{ marginTop: 14, fontSize: "12.5px" }}
        >
          <Icon name="i-link" size="sm" />
          <div className="grow">
            <strong>注册链接已生成</strong>
            <div
              className="mono"
              style={{ marginTop: 5, overflowWrap: "anywhere" }}
            >
              <a className="link" href={result.link}>
                {result.link}
              </a>
            </div>
          </div>
        </div>
      ) : null}
      {result?.kind === "joined" ? (
        <div
          className="banner banner-success"
          role="status"
          style={{ marginTop: 14, fontSize: "12.5px" }}
        >
          <Icon name="i-check-circle" size="sm" />
          <div className="grow">
            <strong>已直接加入组织</strong>
            <div style={{ marginTop: 4 }}>
              {result.email} 已有账号，已加入当前组织。
            </div>
          </div>
        </div>
      ) : null}
    </>
  );
}

function CreateProjectDialog({
  open,
  onClose,
  onCreated,
  onUnauthorized,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: (project: ProjectSummary) => void;
  onUnauthorized: () => void;
}) {
  const [name, setName] = useState("");
  const [hostLabel, setHostLabel] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const nameRef = useRef<HTMLInputElement>(null);

  function handleClose() {
    if (busy) return;
    setError("");
    setName("");
    setHostLabel("");
    onClose();
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError("");
    if (!name.trim()) {
      setError("请先填写项目名称。");
      nameRef.current?.focus();
      return;
    }
    if (!hostLabel.trim()) {
      setError("请先填写主机标签。");
      document.getElementById("create-project-host")?.focus();
      return;
    }
    if (!/^[A-Za-z0-9-]+$/.test(hostLabel.trim())) {
      setError("主机标签只能包含字母、数字与连字符。");
      document.getElementById("create-project-host")?.focus();
      return;
    }
    setBusy(true);
    try {
      const project = await api<ProjectSummary>("/api/projects", {
        method: "POST",
        body: JSON.stringify({ name, hostLabel }),
      });
      setName("");
      setHostLabel("");
      onCreated(project);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有建成项目",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="新建项目"
      subtitle="项目创建后会获得一个独立子域名，公开门户将在这里提供已发布内容。"
      initialFocusRef={nameRef}
      closeOnBackdrop={!busy}
      showCloseButton={!busy}
      form={{ onSubmit: submit, noValidate: true }}
      footer={
        <>
          <Button disabled={busy} onClick={handleClose}>
            取消
          </Button>
          <Button type="submit" variant="primary" disabled={busy}>
            {busy ? "创建中…" : "创建项目"}
          </Button>
        </>
      }
    >
      <Field label="项目名称" htmlFor="create-project-name" required>
        <input
          ref={nameRef}
          id="create-project-name"
          className="input"
          name="name"
          type="text"
          value={name}
          onChange={(event) => setName(event.target.value)}
          placeholder="例如：云杉支付 API"
          required
        />
      </Field>
      <Field
        label="主机标签"
        htmlFor="create-project-host"
        required
        hint="只能包含字母、数字与连字符。主机标签创建后不能修改。"
      >
        <input
          id="create-project-host"
          className="input"
          name="hostLabel"
          type="text"
          value={hostLabel}
          onChange={(event) => setHostLabel(event.target.value)}
          placeholder="pay"
          pattern="[A-Za-z0-9-]+"
          required
        />
      </Field>
      <div className="banner" style={{ background: "var(--surface-sunken)" }}>
        <Icon
          name="i-info"
          size="sm"
          style={{ color: "var(--muted)", marginTop: 2 }}
        />
        <div className="grow">
          创建后你将成为项目管理员。接下来可以创建版本、导入 OpenAPI
          规格，并配置门户外观。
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