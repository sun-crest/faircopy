"use client";

import { renderMarkdown, type LinkTargets } from "@faircopy/render";
import { useEffect, useRef, useState } from "react";

export type MarkdownViewProps = {
  source: string;
  linkTargets?: LinkTargets;
  /** 渲染内容写入 DOM 后回调，供门户提取标题生成目录；不改变 Markdown 输出语义。 */
  onRendered?: (container: HTMLDivElement) => void;
};

export function MarkdownView({
  source,
  linkTargets,
  onRendered,
}: MarkdownViewProps) {
  const [html, setHtml] = useState("");
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    let live = true;
    renderMarkdown(source, { linkTargets }).then((next) => {
      if (live) setHtml(next);
    });
    return () => {
      live = false;
    };
  }, [source, linkTargets]);

  useEffect(() => {
    if (!onRendered) return;
    const container = containerRef.current;
    if (container) onRendered(container);
  }, [html, onRendered]);

  return (
    <div
      ref={containerRef}
      className="prose"
      dangerouslySetInnerHTML={{ __html: html }}
    />
  );
}
