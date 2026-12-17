"use client";

import { useCallback } from "react";
import type {
  LinkTargets,
  OperationContent,
  PortalOperation,
} from "@/lib/types";
import { MarkdownView } from "../markdown-view";
import { Icon } from "../ui/icon";
import { useToast } from "../ui/toast";

const PARAM_GROUPS = [
  { key: "path", title: "路径参数" },
  { key: "query", title: "查询参数" },
  { key: "header", title: "请求头参数" },
  { key: "cookie", title: "Cookie 参数" },
];

type ParameterRow = {
  name: string;
  type: string;
  required: boolean;
  description: string | null;
};

function fallbackCopy(text: string): boolean {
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
}

function CopyButton({ text }: { text: string }) {
  const { toast } = useToast();
  const copy = useCallback(async () => {
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(text);
      } else if (!fallbackCopy(text)) {
        throw new Error("clipboard unavailable");
      }
      toast("已复制示例");
    } catch {
      toast("复制失败，请手动选择示例文本", { warn: true });
    }
  }, [text, toast]);
  return (
    <button
      className="copy-btn"
      type="button"
      aria-label="复制示例"
      title="复制示例"
      onClick={() => void copy()}
    >
      <Icon name="i-copy" size="sm" />
      复制
    </button>
  );
}

function CodeBlock({
  code,
  mediaType,
}: {
  code: string;
  mediaType: string | null;
}) {
  const language =
    mediaType?.includes("json") ? "JSON" : (mediaType ?? "示例");
  return (
    <div className="code-block">
      <div className="code-head">
        <span className="code-lang">{language}</span>
        <CopyButton text={code} />
      </div>
      <pre>
        <code>{code}</code>
      </pre>
    </div>
  );
}

function ParamsTable({
  rows,
  linkTargets,
}: {
  rows: ParameterRow[];
  linkTargets: LinkTargets;
}) {
  return (
    <table className="params-table">
      <thead>
        <tr>
          <th>参数</th>
          <th>类型</th>
          <th>必填</th>
          <th>说明</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((row, index) => (
          <tr key={`${row.name}-${index}`}>
            <td>
              <span className="param-name">{row.name}</span>
            </td>
            <td>
              <span className="param-type">{row.type || "any"}</span>
            </td>
            <td>
              {row.required ? (
                <span className="req">必填</span>
              ) : (
                <span className="opt">可选</span>
              )}
            </td>
            <td>
              <div className="param-desc">
                {row.description?.trim() ? (
                  <MarkdownView
                    source={row.description}
                    linkTargets={linkTargets}
                  />
                ) : (
                  <span className="muted">—</span>
                )}
              </div>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}

function ContentBlock({
  content,
  kind,
  linkTargets,
}: {
  content: OperationContent;
  kind: "request" | "response";
  linkTargets: LinkTargets;
}) {
  const fieldRows: ParameterRow[] = content.fields.map((field) => ({
    name: field.name,
    type: field.type,
    required: field.required,
    description: field.description,
  }));
  return (
    <div className="content-block">
      {content.mediaType ? (
        <div className="media-type">{content.mediaType}</div>
      ) : null}
      {fieldRows.length > 0 ? (
        <>
          <h5>{kind === "request" ? "请求体参数" : "响应字段"}</h5>
          <ParamsTable rows={fieldRows} linkTargets={linkTargets} />
        </>
      ) : null}
      {content.example ? (
        <>
          <h5>{kind === "request" ? "请求示例" : "响应示例"}</h5>
          <CodeBlock code={content.example} mediaType={content.mediaType} />
        </>
      ) : null}
      {fieldRows.length === 0 && !content.example && content.schemaType ? (
        <p className="content-summary">
          结构：<code>{content.schemaType}</code>
        </p>
      ) : null}
    </div>
  );
}

export function OperationDetailsPanel({
  operation,
  linkTargets,
}: {
  operation: PortalOperation;
  linkTargets: LinkTargets;
}) {
  const parameters = operation.parameters ?? [];
  const requestBody = operation.requestBody ?? null;
  const responses = operation.responses ?? [];
  const hasDetails =
    parameters.length > 0 || requestBody !== null || responses.length > 0;
  if (!hasDetails) return null;

  return (
    <div className="endpoint-details">
      {PARAM_GROUPS.map((group) => {
        const rows = parameters.filter((item) => item.in === group.key);
        if (rows.length === 0) return null;
        return (
          <div className="endpoint-section" key={group.key}>
            <h4>{group.title}</h4>
            <ParamsTable rows={rows} linkTargets={linkTargets} />
          </div>
        );
      })}

      {requestBody ? (
        <div className="endpoint-section">
          <h4>
            请求体
            {requestBody.required ? (
              <span className="req">必填</span>
            ) : (
              <span className="opt">可选</span>
            )}
          </h4>
          {requestBody.description?.trim() ? (
            <div className="endpoint-body-desc">
              <MarkdownView
                source={requestBody.description}
                linkTargets={linkTargets}
              />
            </div>
          ) : null}
          {requestBody.contents.length === 0 ? (
            <p className="muted">没有请求体内容。</p>
          ) : (
            requestBody.contents.map((content, index) => (
              <ContentBlock
                key={`${content.mediaType}-${index}`}
                content={content}
                kind="request"
                linkTargets={linkTargets}
              />
            ))
          )}
        </div>
      ) : null}

      {responses.length > 0 ? (
        <div className="endpoint-section">
          <h4>响应</h4>
          {responses.map((response, index) => (
            <div className="response-block" key={`${response.status}-${index}`}>
              <div className="resp-head">
                <span
                  className={`status-code${
                    response.status.startsWith("2") ? "" : " err"
                  }`}
                >
                  {response.status}
                </span>
                {response.description?.trim() ? (
                  <div className="response-desc">
                    <MarkdownView
                      source={response.description}
                      linkTargets={linkTargets}
                    />
                  </div>
                ) : null}
              </div>
              {response.contents.map((content, contentIndex) => (
                <ContentBlock
                  key={`${content.mediaType}-${contentIndex}`}
                  content={content}
                  kind="response"
                  linkTargets={linkTargets}
                />
              ))}
            </div>
          ))}
        </div>
      ) : null}
    </div>
  );
}
