"use client";

import { useRef, useState } from "react";
import { api, ApiError } from "@/lib/api";
import type {
  ImportedSpec,
  ParsedSpec,
  SpecOperation,
  SpecSummary,
} from "@/lib/types";
import { Badge } from "./ui/badge";
import { Button } from "./ui/button";
import { Field } from "./ui/field";
import { Icon } from "./ui/icon";
import { Modal } from "./ui/modal";

type Step = "input" | "preview" | "success";
type InputMode = "paste" | "file";

const METHOD_CLASS: Record<string, string> = {
  GET: "method-get",
  POST: "method-post",
  PUT: "method-put",
  PATCH: "method-patch",
  DELETE: "method-delete",
};

function methodClass(method: string): string {
  return METHOD_CLASS[method.toUpperCase()] ?? "method-neutral";
}

function operationSummary(operation: SpecOperation): string {
  const parts: string[] = [];
  if (operation.summary) parts.push(operation.summary);
  if (operation.tags.length > 0) {
    parts.push(`分组: ${operation.tags.join(", ")}`);
  }
  return parts.join(" · ");
}

/** 导入规格：输入 → 解析预览 → 保存草稿。只收集输入和展示结果，写入由领域接口负责。 */
export function SpecImportDialog({
  projectId,
  versionId,
  specs,
  open,
  onClose,
  onImported,
  onUnauthorized,
}: {
  projectId: string;
  versionId: string;
  specs: SpecSummary[];
  open: boolean;
  onClose: () => void;
  onImported: (spec: ImportedSpec) => void;
  onUnauthorized: () => void;
}) {
  const [step, setStep] = useState<Step>("input");
  const [mode, setMode] = useState<InputMode>("paste");
  const [document, setDocument] = useState("");
  const [fileName, setFileName] = useState("");
  const [replaceWith, setReplaceWith] = useState("");
  const [preview, setPreview] = useState<ParsedSpec | null>(null);
  const [imported, setImported] = useState<ImportedSpec | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const fileInput = useRef<HTMLInputElement>(null);

  function reset() {
    setStep("input");
    setMode("paste");
    setDocument("");
    setFileName("");
    setReplaceWith("");
    setPreview(null);
    setImported(null);
    setError("");
    setBusy(false);
    if (fileInput.current) fileInput.current.value = "";
  }

  function handleClose() {
    if (busy) return;
    reset();
    onClose();
  }

  function handleDone() {
    if (busy) return;
    reset();
    onClose();
  }

  function switchMode(next: InputMode) {
    if (busy || next === mode) return;
    setMode(next);
    setError("");
    if (next === "paste") {
      setFileName("");
      if (fileInput.current) fileInput.current.value = "";
    }
  }

  async function pickFile(file: File | null) {
    if (!file) return;
    setError("");
    setPreview(null);
    setImported(null);
    setFileName(
      `${file.name}（${Math.max(1, Math.round(file.size / 1024))} KB）`,
    );
    try {
      setDocument(await file.text());
    } catch {
      setDocument("");
      setFileName("");
      setError("无法读取所选文件");
    }
  }

  async function parse() {
    setError("");
    if (!document.trim() || (mode === "file" && !fileName)) {
      setError("请先粘贴 OpenAPI 文档或选择文件");
      return;
    }
    setBusy(true);
    try {
      const result = await api<ParsedSpec>(
        `/api/projects/${projectId}/versions/${versionId}/specs/preview`,
        { method: "POST", body: JSON.stringify({ document }) },
      );
      setPreview(result);
      setStep("preview");
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setPreview(null);
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "这份文档无法解析",
      );
    } finally {
      setBusy(false);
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
      setStep("success");
      setDocument("");
      setFileName("");
      setReplaceWith("");
      if (fileInput.current) fileInput.current.value = "";
      onImported(result);
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 401) {
        onUnauthorized();
        return;
      }
      setError(
        caught instanceof ApiError && caught.message
          ? caught.message
          : "没有保存这份规格",
      );
    } finally {
      setBusy(false);
    }
  }

  const footer =
    step === "input" ? (
      <>
        <span className="left">第 1 步，共 2 步 · 解析预览</span>
        <Button disabled={busy} onClick={handleClose}>
          取消
        </Button>
        <Button
          variant="primary"
          disabled={busy}
          onClick={() => {
            void parse();
          }}
        >
          {busy ? "解析中…" : "解析预览"}
        </Button>
      </>
    ) : step === "preview" ? (
      <>
        <span className="left">第 2 步，共 2 步 · 确认保存</span>
        <Button disabled={busy} onClick={handleClose}>
          取消
        </Button>
        <Button
          variant="primary"
          disabled={busy}
          onClick={() => {
            void save();
          }}
        >
          {busy ? "保存中…" : "保存草稿"}
        </Button>
      </>
    ) : (
      <>
        <span className="left">导入完成</span>
        <Button variant="primary" onClick={handleDone}>
          完成
        </Button>
      </>
    );

  return (
    <Modal
      open={open}
      onClose={handleClose}
      title="导入 OpenAPI 规格"
      subtitle="解析预览后保存为当前版本的草稿，不会改动已发布副本。"
      wide
      closeOnBackdrop={!busy}
      showCloseButton={!busy}
      footer={footer}
    >
      {step === "input" ? (
        <>
          <div className="segmented" role="tablist" aria-label="导入方式">
            <button
              type="button"
              role="tab"
              aria-selected={mode === "paste"}
              onClick={() => switchMode("paste")}
            >
              粘贴文档
            </button>
            <button
              type="button"
              role="tab"
              aria-selected={mode === "file"}
              onClick={() => switchMode("file")}
            >
              上传文件
            </button>
          </div>

          {mode === "paste" ? (
            <Field
              label="OpenAPI 3 文档（JSON 或 YAML）"
              htmlFor="spec-import-document"
              hint="只接受 OpenAPI 3（JSON 或 YAML）。规格无法解析时整次拒绝。"
            >
              <textarea
                id="spec-import-document"
                className="textarea spec-textarea"
                rows={8}
                value={document}
                onChange={(event) => {
                  setDocument(event.target.value);
                  if (error) setError("");
                }}
                placeholder={"openapi: 3.0.3\ninfo:\n  title: …"}
              />
            </Field>
          ) : (
            <div>
              <label
                className="dropzone"
                htmlFor="spec-import-file"
                onDragOver={(event) => event.preventDefault()}
                onDrop={(event) => {
                  event.preventDefault();
                  void pickFile(event.dataTransfer.files?.[0] ?? null);
                }}
              >
                <Icon name="i-upload" />
                <span>
                  <strong>选择文件</strong> 或把 OpenAPI 文件拖到这里
                </span>
                <span style={{ fontSize: 12 }}>
                  支持 .yaml / .yml / .json
                </span>
              </label>
              <input
                ref={fileInput}
                id="spec-import-file"
                type="file"
                className="sr-only"
                accept=".yaml,.yml,.json,application/yaml,application/json,text/yaml,text/json"
                onChange={(event) => {
                  const file = event.target.files?.[0] ?? null;
                  if (fileInput.current) fileInput.current.value = "";
                  void pickFile(file);
                }}
              />
              <p
                className="field-hint"
                style={{ marginTop: 8, textAlign: "center" }}
              >
                {fileName ? `已选择 ${fileName}` : "还没有选择文件"}
              </p>
            </div>
          )}

          <Field
            label="替换已有规格（可选）"
            htmlFor="spec-import-replace"
            hint="选择已有规格会覆盖它的草稿，不改动已发布副本。"
          >
            <select
              id="spec-import-replace"
              className="select"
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
          </Field>

          {error ? (
            <p className="field-error" role="alert">
              <Icon name="i-alert" size="sm" />
              <span>{error}</span>
            </p>
          ) : null}
        </>
      ) : step === "preview" && preview ? (
        <>
          <div className="preview-box">
            <div className="preview-box-head">
              <span>
                <strong>{preview.label || "（无标题）"}</strong>
              </span>
              <Badge variant="published">
                可导入 · {preview.operations.length} 个操作
              </Badge>
            </div>
            {preview.operations.length === 0 ? (
              <p className="muted" style={{ padding: 14 }}>
                这份规格没有操作。
              </p>
            ) : (
              <div className="op-list">
                {preview.operations.map((operation, index) => {
                  const summary = operationSummary(operation);
                  return (
                    <div
                      className="op-row"
                      key={`${operation.method} ${operation.path} ${index}`}
                    >
                      <span
                        className={`method ${methodClass(operation.method)}`}
                      >
                        {operation.method}
                      </span>
                      <span className="path">{operation.path}</span>
                      {summary ? <span className="sum">{summary}</span> : null}
                    </div>
                  );
                })}
              </div>
            )}
          </div>
          <div className="banner banner-info">
            <Icon name="i-info" />
            <div className="grow">
              {replaceWith
                ? "保存后会覆盖所选规格的草稿，不改动已发布副本。"
                : "保存后会作为新规格写入当前版本的草稿。"}
              生成的 API
              分组默认可见性为内部；门户只有在项目管理员把分组改为公开并发布这一版后才会显示。
            </div>
          </div>
          {error ? (
            <p className="field-error" role="alert">
              <Icon name="i-alert" size="sm" />
              <span>{error}</span>
            </p>
          ) : null}
        </>
      ) : step === "success" && imported ? (
        <div className="import-success">
          <span className="ok-ring">
            <Icon name="i-check" />
          </span>
          <h3>已保存为草稿</h3>
          <p>
            {imported.label || "（无标题）"}（{imported.operationCount} 个操作，
            {imported.groups.length} 个分组）已写入当前版本的草稿。已发布快照没有变化，门户在下次发布前不受影响。
          </p>
          <Badge variant="draft">草稿 · 等待发布</Badge>
        </div>
      ) : null}
    </Modal>
  );
}