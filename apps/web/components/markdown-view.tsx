"use client";

import { renderMarkdown, type LinkTargets } from "@faircopy/render";
import { useEffect, useState } from "react";

export function MarkdownView({
  source,
  linkTargets,
}: {
  source: string;
  linkTargets?: LinkTargets;
}) {
  const [html, setHtml] = useState("");

  useEffect(() => {
    let live = true;
    renderMarkdown(source, { linkTargets }).then((next) => {
      if (live) setHtml(next);
    });
    return () => {
      live = false;
    };
  }, [source, linkTargets]);

  return <div className="prose" dangerouslySetInnerHTML={{ __html: html }} />;
}
