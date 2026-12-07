"use client";

import Link from "next/link";
import { FormEvent, useEffect, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type { ProjectDetail, VersionState } from "@/lib/types";
import { isAdmin, roleLabel } from "@/lib/types";
import { Missing } from "./missing";

export function ProjectScreen({ projectId }: { projectId: string }) {
  const [project, setProject] = useState<ProjectDetail | null>(null);
  const [missing, setMissing] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    api<ProjectDetail>(`/api/projects/${projectId}`)
      .then(setProject)
      .catch((caught: unknown) => {
        if (caught instanceof ApiError && caught.status === 404) setMissing(true);
        else setError("没有打开项目");
      });
  }, [projectId]);

  if (missing) return <Missing />;
  if (!project) return <main className="shell">{error || "正在打开…"}</main>;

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
    </main>
  );
}
