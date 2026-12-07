import assert from "node:assert/strict";
import test from "node:test";
import { renderMarkdown } from "../src/index.ts";

test("renders markdown to html", async () => {
  const html = await renderMarkdown("Hello **Faircopy**");
  assert.match(html, /<strong>Faircopy<\/strong>/);
});
