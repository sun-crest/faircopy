"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type { ImportedSpec, ParsedSpec, SpecSummary } from "@/lib/types";

/** 导入规格：粘贴或选文件 → 解析预览 → 保存草稿。组件只收集输入和展示结果。 */
export function SpecImportSection({
  projectId,
  versionId,
}: {
  projectId: string;
  versionId: string;
}) {
  const [document, setDocument] = useState("");
  const [preview, setPreview] = useState<ParsedSpec | null>(null);
  const [specs, setSpecs] = useState<SpecSummary[]>([]);
  const [replaceWith, setReplaceWith] = useState("");
  const [imported, setImported] = useState<ImportedSpec | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const fileInput = useRef<HTMLInputElement>(null);

  const loadSpecs = useCallback(() => {
    api<SpecSummary[]>(`/api/projects/${projectId}/versions/${versionId}/specs`)
      .then(setSpecs)
      .catch(() => setSpecs([]));
  }, [projectId, versionId]);

  useEffect(() => {
    loadSpecs();
  }, [loadSpecs]);

  async function pickFile(file: File | null) {
    if (!file) return;
    setError("");
    setPreview(null);
    setImported(null);
    setDocument(await file.text());
  }

  async function parse() {
    setError("");
    setImported(null);
    if (!document.trim()) {
      setError("请先粘贴 OpenAPI 文档或选择文件");
      return;
    }
    try {
      const result = await api<ParsedSpec>(
        `/api/projects/${projectId}/versions/${versionId}/specs/preview`,
        { method: "POST", body: JSON.stringify({ document }) },
      );
      setPreview(result);
    } catch (caught) {
      setPreview(null);
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "这份文档无法解析",
      );
    }
  }

  async function save() {
    setError("");
    setBusy(true);
    try {
      const result = await api<ImportedSpec>(
        `/api/projects/${projectId}/versions/${versionId}/specs`,
        {
          method: "POST",
          body: JSON.stringify({ document, specId: replaceWith || null }),
        },
      );
      setImported(result);
      setPreview(null);
      setReplaceWith("");
      setDocument("");
      loadSpecs();
    } catch (caught) {
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有保存这份规格",
      );
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="stack">
      <h2>导入规格</h2>
      <label>
        OpenAPI 3 文档（JSON 或 YAML）
        <textarea
          name="document"
          rows={10}
          value={document}
          onChange={(event) => setDocument(event.target.value)}
          placeholder={"openapi: 3.0.3\ninfo:\n  title: …"}
        />
      </label>
      <input
        ref={fileInput}
        type="file"
        accept=".yaml,.yml,.json,application/yaml,application/json,text/yaml,text/json"
        onChange={(event) => {
          pickFile(event.target.files?.[0] ?? null);
          if (fileInput.current) fileInput.current.value = "";
        }}
      />
      {specs.length > 0 ? (
        <label>
          替换已有规格（不选则作为新规格导入）
          <select
            value={replaceWith}
            onChange={(event) => setReplaceWith(event.target.value)}
          >
            <option value="">作为新规格导入</option>
            {specs.map((spec) => (
              <option key={spec.specId} value={spec.specId}>
                {spec.label || "（无标题）"} · {spec.operationCount} 个操作
              </option>
            ))}
          </select>
        </label>
      ) : null}
      <div className="row">
        <button type="button" onClick={parse}>
          解析
        </button>
        {preview ? (
          <button type="button" onClick={save} disabled={busy}>
            保存草稿
          </button>
        ) : null}
      </div>
      {error ? <p className="error">{error}</p> : null}
      {imported ? (
        <p>
          已保存草稿：{imported.label || "这份规格"}（{imported.operationCount} 个操作，
          {imported.groups.length} 个分组）。分组默认内部；项目管理员把它改为公开并发布这一版后，
          门户才会显示。
        </p>
      ) : null}
      {preview ? (
        <>
          <p className="muted">
            {preview.label || "（无标题）"} · {preview.operations.length} 个操作
          </p>
          <ul className="list">
            {preview.operations.map((operation) => (
              <li key={`${operation.method} ${operation.path}`}>
                <code>{operation.method}</code> {operation.path}
                {operation.summary ? <span className="muted"> · {operation.summary}</span> : null}
                {operation.tags.length > 0 ? (
                  <span className="muted">
                    {" "}
                    分组: {operation.tags.join(", ")}
                  </span>
                ) : null}
              </li>
            ))}
          </ul>
        </>
      ) : null}
      {specs.length > 0 ? (
        <p className="muted">
          这一版已有规格:{" "}
          {specs
            .map((spec) => `${spec.label || "（无标题）"}（${spec.operationCount}）`)
            .join("、")}
          。再次导入相同规格时请选择它，只替换草稿。
        </p>
      ) : null}
    </section>
  );
}