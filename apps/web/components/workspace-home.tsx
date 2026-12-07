"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { HealthStatus } from "@/app/health-status";
import { api, ApiError } from "@/lib/api";
import type { ProjectSummary, Session } from "@/lib/types";
import { roleLabel } from "@/lib/types";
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
  const [projects, setProjects] = useState<ProjectSummary[]>([]);
  const [mode, setMode] = useState<"register" | "login">("register");
  const [error, setError] = useState("");

  useEffect(() => {
    api<Session>("/api/me")
      .then(async (next) => {
        setSession(next);
        setProjects(await api<ProjectSummary[]>("/api/projects"));
      })
      .catch(() => setSession(null));
  }, []);

  if (session === undefined) return <main className="shell">正在打开…</main>;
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
          onDone={async (next) => {
            setSession(next);
            setProjects(await api<ProjectSummary[]>("/api/projects"));
          }}
          onError={setError}
        />
        {error ? <p className="error">{error}</p> : null}
        <HealthStatus />
      </main>
    );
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
        <button
          type="button"
          onClick={async () => {
            await api("/api/logout", { method: "POST" });
            setSession(null);
            setProjects([]);
          }}
        >
          退出
        </button>
      </header>
      <h1>项目</h1>
      <CreateProject
        onCreated={(project) => setProjects((current) => [...current, project])}
      />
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
