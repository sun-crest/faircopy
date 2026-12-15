import rehypeStringify from "rehype-stringify";
import remarkParse from "remark-parse";
import remarkRehype from "remark-rehype";
import { unified } from "unified";

export type LinkTargets = {
  pages: Record<string, string>;
  operations: Record<string, string>;
};

export type RenderOptions = {
  linkTargets?: LinkTargets;
};

type HastNode = {
  type: string;
  tagName?: string;
  value?: string;
  properties?: Record<string, unknown>;
  children?: HastNode[];
};

const DANGEROUS_SCHEME = /^(javascript|data|vbscript|blob):/i;

function isDangerousHref(href: string): boolean {
  return DANGEROUS_SCHEME.test(href.replace(/[\u0000- ]+/g, ""));
}

function stripLink(anchor: HastNode) {
  anchor.tagName = "span";
  anchor.properties = {};
}

/**
 * 只改写文档链接。图片、外部 URL、fragment、协议相对和站内绝对路径保持原样。
 * 不在目标映射里的相对链接和 operation: 链接变成不可用文本，不请求也不展示目标信息。
 * 危险 scheme 只保留作者写的文字，既不作为 href，也不追加「（不可用）」。
 */
export function resolveDocumentLink(
  href: string,
  targets: LinkTargets,
): { href: string } | null {
  if (isDangerousHref(href)) return null;
  if (href.startsWith("operation:")) {
    const match =
      /^operation:([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\/([A-Za-z]+)\/(.*)$/.exec(
        href,
      );
    if (!match) return null;
    const path = match[3].startsWith("/") ? match[3].slice(1) : match[3];
    const key = `${match[1].toLowerCase()}/${match[2].toUpperCase()}/${path}`;
    const target = targets.operations[key];
    return target ? { href: target } : null;
  }
  if (/^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(href)) return { href };
  if (href.startsWith("//") || href.startsWith("#") || href.startsWith("/")) {
    return { href };
  }
  const hash = href.indexOf("#");
  const slug = hash >= 0 ? href.slice(0, hash) : href;
  const fragment = hash >= 0 ? href.slice(hash) : "";
  const target = targets.pages[slug];
  return target ? { href: target + fragment } : null;
}

function rehypeDocumentLinks(targets: LinkTargets | undefined) {
  return (tree: HastNode) => {
    rewrite(tree, targets);
  };
}

function rewrite(node: HastNode, targets: LinkTargets | undefined) {
  if (!node.children) return;
  for (const child of node.children) {
    if (child.type === "element" && child.tagName === "a") {
      const href = child.properties?.href;
      if (typeof href === "string" && isDangerousHref(href)) {
        stripLink(child);
      } else if (typeof href === "string" && targets) {
        const resolved = resolveDocumentLink(href, targets);
        if (resolved) {
          child.properties = { ...child.properties, href: resolved.href };
        } else {
          markUnavailable(child);
        }
      }
    }
    rewrite(child, targets);
  }
}

function markUnavailable(anchor: HastNode) {
  anchor.tagName = "span";
  anchor.properties = { className: ["unavailable-link"] };
  anchor.children = [
    ...(anchor.children ?? []),
    { type: "text", value: "（不可用）" },
  ];
}

export async function renderMarkdown(
  source: string,
  options: RenderOptions = {},
): Promise<string> {
  const file = await unified()
    .use(remarkParse)
    .use(remarkRehype)
    .use(rehypeDocumentLinks, options.linkTargets)
    .use(rehypeStringify)
    .process(source);
  return String(file);
}
