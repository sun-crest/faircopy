"use client";

import { markdown } from "@codemirror/lang-markdown";
import { EditorState } from "@codemirror/state";
import { EditorView, basicSetup } from "codemirror";
import { useEffect, useRef } from "react";

export type MarkdownInsert = (text: string) => void;

export function MarkdownEditor({
  initial,
  onChange,
  onReady,
}: {
  initial: string;
  onChange: (value: string) => void;
  onReady?: (insert: MarkdownInsert) => void;
}) {
  const parent = useRef<HTMLDivElement>(null);
  const onChangeRef = useRef(onChange);
  const onReadyRef = useRef(onReady);
  onChangeRef.current = onChange;
  onReadyRef.current = onReady;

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
          EditorView.updateListener.of((update) => {
            if (update.docChanged) {
              onChangeRef.current(update.state.doc.toString());
            }
          }),
        ],
      }),
    });
    onReadyRef.current?.((text) => {
      view.dispatch(view.state.replaceSelection(text));
      view.focus();
    });
    return () => view.destroy();
  }, [initial]);

  return <div ref={parent} />;
}
