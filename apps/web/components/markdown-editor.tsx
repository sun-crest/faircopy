"use client";

import { markdown } from "@codemirror/lang-markdown";
import { HighlightStyle, syntaxHighlighting } from "@codemirror/language";
import { EditorState } from "@codemirror/state";
import { EditorView, basicSetup } from "codemirror";
import { tags } from "@lezer/highlight";
import { useEffect, useRef } from "react";

export type MarkdownInsertMode = "inline" | "block";
export type MarkdownInsert = (text: string, mode?: MarkdownInsertMode) => void;

const editorTheme = EditorView.theme(
  {
    "&": {
      height: "100%",
      backgroundColor: "transparent",
      color: "var(--ink-soft)",
    },
    "&.cm-focused": {
      outline: "none",
    },
    ".cm-scroller": {
      fontFamily: "var(--font-mono)",
      fontSize: "13.5px",
      lineHeight: "24.3px",
      overflow: "auto",
      paddingTop: "14px",
    },
    ".cm-content": {
      padding: "4px 20px 48px 12px",
      caretColor: "var(--ink)",
    },
    ".cm-line": {
      padding: "0 2px",
    },
    ".cm-gutters": {
      backgroundColor: "var(--surface-sunken)",
      borderRight: "1px solid var(--line)",
      color: "var(--faint)",
    },
    ".cm-lineNumbers .cm-gutterElement": {
      padding: "0 10px 0 12px",
      minWidth: "40px",
    },
    ".cm-activeLine": {
      backgroundColor: "color-mix(in srgb, var(--accent) 5%, transparent)",
    },
    ".cm-activeLineGutter": {
      backgroundColor: "color-mix(in srgb, var(--accent) 8%, transparent)",
      color: "var(--ink-soft)",
    },
    ".cm-cursor, .cm-dropCursor": {
      borderLeftColor: "var(--ink)",
    },
    ".cm-selectionBackground": {
      backgroundColor: "color-mix(in srgb, var(--accent) 24%, transparent)",
    },
    "&.cm-focused > .cm-scroller > .cm-selectionLayer .cm-selectionBackground":
      {
        backgroundColor: "color-mix(in srgb, var(--accent) 24%, transparent)",
      },
    ".cm-content ::selection": {
      backgroundColor: "color-mix(in srgb, var(--accent) 24%, transparent)",
    },
    ".cm-matchingBracket": {
      backgroundColor: "color-mix(in srgb, var(--accent) 18%, transparent)",
      outline: "1px solid var(--accent-line)",
    },
    ".cm-searchMatch": {
      backgroundColor: "var(--mark-bg)",
    },
    ".cm-tooltip": {
      backgroundColor: "var(--surface-raised)",
      border: "1px solid var(--line)",
      color: "var(--ink)",
    },
    ".cm-panels": {
      backgroundColor: "var(--surface-sunken)",
      color: "var(--ink-soft)",
      borderColor: "var(--line)",
    },
  },
  { dark: false },
);

const markdownHighlight = HighlightStyle.define([
  { tag: tags.heading1, color: "var(--ink)", fontWeight: "700" },
  { tag: tags.heading2, color: "var(--ink)", fontWeight: "700" },
  {
    tag: [
      tags.heading3,
      tags.heading4,
      tags.heading5,
      tags.heading6,
      tags.heading,
    ],
    color: "var(--ink)",
    fontWeight: "600",
  },
  { tag: tags.strong, color: "var(--ink)", fontWeight: "700" },
  { tag: tags.emphasis, fontStyle: "italic" },
  {
    tag: tags.strikethrough,
    color: "var(--muted)",
    textDecoration: "line-through",
  },
  {
    tag: tags.link,
    color: "var(--accent)",
    textDecoration: "underline",
  },
  { tag: tags.url, color: "var(--muted)" },
  { tag: tags.monospace, color: "var(--accent-strong)" },
  { tag: tags.quote, color: "var(--muted)", fontStyle: "italic" },
  { tag: tags.meta, color: "var(--faint)" },
  { tag: tags.comment, color: "var(--faint)", fontStyle: "italic" },
  { tag: tags.escape, color: "var(--accent)" },
  { tag: tags.character, color: "var(--violet)" },
  { tag: tags.labelName, color: "var(--muted)" },
  { tag: tags.string, color: "var(--green)" },
  { tag: tags.processingInstruction, color: "var(--faint)" },
  { tag: tags.contentSeparator, color: "var(--faint)" },
  { tag: tags.keyword, color: "var(--accent)" },
  { tag: tags.number, color: "var(--violet)" },
  { tag: tags.atom, color: "var(--violet)" },
]);

export function MarkdownEditor({
  initial,
  onChange,
  onReady,
  onPasteFiles,
}: {
  initial: string;
  onChange: (value: string) => void;
  onReady?: (insert: MarkdownInsert) => void;
  onPasteFiles?: (files: File[]) => void;
}) {
  const parent = useRef<HTMLDivElement>(null);
  const onChangeRef = useRef(onChange);
  const onReadyRef = useRef(onReady);
  const onPasteFilesRef = useRef(onPasteFiles);
  onChangeRef.current = onChange;
  onReadyRef.current = onReady;
  onPasteFilesRef.current = onPasteFiles;

  useEffect(() => {
    if (!parent.current) return;
    const view = new EditorView({
      parent: parent.current,
      state: EditorState.create({
        doc: initial,
        extensions: [
          basicSetup,
          markdown(),
          EditorView.lineWrapping,
          EditorView.contentAttributes.of({
            "aria-label": "Markdown 正文",
            spellcheck: "false",
          }),
          editorTheme,
          syntaxHighlighting(markdownHighlight),
          EditorView.updateListener.of((update) => {
            if (update.docChanged) {
              onChangeRef.current(update.state.doc.toString());
            }
          }),
          EditorView.domEventHandlers({
            paste(event) {
              if (!(event instanceof ClipboardEvent)) return false;
              const files = Array.from(event.clipboardData?.files ?? []);
              if (files.length === 0) return false;
              const handler = onPasteFilesRef.current;
              if (!handler) return false;
              event.preventDefault();
              handler(files);
              return true;
            },
          }),
        ],
      }),
    });
    onReadyRef.current?.((text, mode = "inline") => {
      if (mode === "block") {
        const state = view.state;
        const pos = state.selection.main.from;
        const before = state.sliceDoc(0, pos);
        const needsNewline = pos > 0 && !before.endsWith("\n");
        const content = `${needsNewline ? "\n" : ""}${text}\n`;
        view.dispatch(state.replaceSelection(content));
      } else {
        view.dispatch(view.state.replaceSelection(text));
      }
      view.focus();
    });
    return () => view.destroy();
  }, [initial]);

  return <div ref={parent} className="editor-host" />;
}