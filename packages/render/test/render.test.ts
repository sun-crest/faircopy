import assert from "node:assert/strict";
import test from "node:test";
import type { LinkTargets } from "../src/index.ts";
import { renderMarkdown } from "../src/index.ts";

const SPEC = "6f0c9c2e-1b1a-4f5e-9d6c-1234567890ab";

const targets: LinkTargets = {
  pages: { guide: "/v/v1/guide" },
  operations: {
    [`${SPEC}/GET/pets`]: "/v/v1/pets#operation-get-pets",
  },
};

test("renders markdown to html", async () => {
  const html = await renderMarkdown("Hello **Faircopy**");
  assert.match(html, /<strong>Faircopy<\/strong>/);
});

test("rewrites a page link that is in the target map", async () => {
  const html = await renderMarkdown("[指南](guide)", { linkTargets: targets });
  assert.match(html, /<a href="\/v\/v1\/guide">指南<\/a>/);
});

test("marks a missing page target unavailable without leaking anything", async () => {
  const html = await renderMarkdown("[秘密](secret)", { linkTargets: targets });
  assert.match(html, /<span class="unavailable-link">秘密（不可用）<\/span>/);
  assert.doesNotMatch(html, /href=/);
});

test("keeps external, mailto, fragment, protocol-relative and site paths", async () => {
  const html = await renderMarkdown(
    [
      "[外部](https://example.com/doc)",
      "[邮件](mailto:docs@example.com)",
      "[锚点](#section)",
      "[协议相对](//cdn.example.com/x)",
      "[站内路径](/api/attachments/abc)",
    ].join("\n\n"),
    { linkTargets: targets },
  );
  assert.match(html, /href="https:\/\/example.com\/doc"/);
  assert.match(html, /href="mailto:docs@example.com"/);
  assert.match(html, /href="#section"/);
  assert.match(html, /href="\/\/cdn.example.com\/x"/);
  assert.match(html, /href="\/api\/attachments\/abc"/);
  assert.doesNotMatch(html, /不可用/);
});

test("strips dangerous schemes with or without a target map", async () => {
  const sources = [
    "[点此](javascript:alert(1))",
    "[点此](JAVASCRIPT:alert(1))",
    "[点此](data:text/html;base64,PHNjcmlwdD4=)",
    "[点此](vbscript:msgbox(1))",
    "[点此](blob:https://example.com/x)",
  ];
  for (const source of sources) {
    for (const options of [{}, { linkTargets: targets }]) {
      const html = await renderMarkdown(source, options);
      assert.doesNotMatch(html, /href/i);
      assert.doesNotMatch(html, /javascript:|data:|vbscript:|blob:/i);
      assert.match(html, /点此/);
      assert.doesNotMatch(html, /不可用/);
    }
  }
});

test("keeps a fragment on a resolved page link", async () => {
  const html = await renderMarkdown("[安装](guide#install)", {
    linkTargets: targets,
  });
  assert.match(html, /<a href="\/v\/v1\/guide#install">安装<\/a>/);
});

test("marks a missing page link unavailable even when it has a fragment", async () => {
  const html = await renderMarkdown("[秘密](secret#install)", {
    linkTargets: targets,
  });
  assert.match(html, /<span class="unavailable-link">秘密（不可用）<\/span>/);
  assert.doesNotMatch(html, /href=/);
  assert.doesNotMatch(html, /secret/);
});

test("resolves an operation link with and without a leading slash", async () => {
  const withSlash = await renderMarkdown(
    `[宠物](operation:${SPEC}/GET//pets)`,
    { linkTargets: targets },
  );
  const withoutSlash = await renderMarkdown(
    `[宠物](operation:${SPEC}/GET/pets)`,
    { linkTargets: targets },
  );
  assert.match(withSlash, /href="\/v\/v1\/pets#operation-get-pets"/);
  assert.match(withoutSlash, /href="\/v\/v1\/pets#operation-get-pets"/);
});

test("marks an unknown or cross-version operation link unavailable", async () => {
  const other = "11111111-2222-3333-4444-555555555555";
  const html = await renderMarkdown(
    `[宠物](operation:${other}/GET/pets)`,
    { linkTargets: targets },
  );
  assert.match(html, /宠物（不可用）/);
  assert.doesNotMatch(html, /href=/);
});

test("leaves attachment images untouched", async () => {
  const html = await renderMarkdown("![图](/api/attachments/abc)", {
    linkTargets: targets,
  });
  assert.match(html, /<img src="\/api\/attachments\/abc" alt="图">/);
  assert.doesNotMatch(html, /不可用/);
});
