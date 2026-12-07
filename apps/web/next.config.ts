import path from "node:path";
import type { NextConfig } from "next";

const repoRoot = path.resolve(process.cwd(), "../..");

const nextConfig: NextConfig = {
  transpilePackages: ["@faircopy/render"],
  turbopack: {
    root: repoRoot,
    resolveAlias: {
      "@faircopy/render": path.join(repoRoot, "packages/render/src/index.ts"),
    },
  },
};

export default nextConfig;
