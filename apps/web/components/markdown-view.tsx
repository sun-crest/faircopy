"use client";

import { renderMarkdown } from "@faircopy/render";
import { useEffect, useState } from "react";

export function MarkdownView({ source }: { source: string }) {
  const [html, setHtml] = useState("");

  useEffect(() => {
    let live = true;
    renderMarkdown(source).then((next) => {
      if (live) setHtml(next);
    });
    return () => {
      live = false;
    };
  }, [source]);

  return <div className="prose" dangerouslySetInnerHTML={{ __html: html }} />;
}
