import { VersionScreen } from "@/components/version-screen";

export const dynamic = "force-dynamic";

export default async function Page({
  params,
}: {
  params: Promise<{ projectId: string; versionId: string }>;
}) {
  const { projectId, versionId } = await params;
  const parentDomain = process.env.FAIRCOPY_PARENT_DOMAIN ?? "";
  return (
    <VersionScreen
      projectId={projectId}
      versionId={versionId}
      parentDomain={parentDomain}
    />
  );
}