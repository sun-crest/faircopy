import { headers } from "next/headers";
import { renderMarkdown } from "@faircopy/render";
import { HealthStatus } from "./health-status";

export default async function Page() {
  const host = (await headers()).get("host") ?? "";
  const surface = surfaceFor(host);
  const title = await renderMarkdown(surface === "workspace" ? "工作区" : "门户");

  return (
    <main>
      <h1>Faircopy</h1>
      <div dangerouslySetInnerHTML={{ __html: title }} />
      <HealthStatus />
    </main>
  );
}

function surfaceFor(hostHeader: string): "workspace" | "portal" {
  const host = hostHeader.split(":")[0].toLowerCase();
  const platform = (process.env.FAIRCOPY_PLATFORM_HOST ?? "localhost")
    .split(":")[0]
    .toLowerCase();
  return host === platform ? "workspace" : "portal";
}
