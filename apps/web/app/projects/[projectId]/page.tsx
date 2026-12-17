import { ProjectScreen } from "@/components/project-screen";

export const dynamic = "force-dynamic";

export default async function Page({
  params,
}: {
  params: Promise<{ projectId: string }>;
}) {
  const { projectId } = await params;
  const parentDomain = process.env.FAIRCOPY_PARENT_DOMAIN ?? "";
  return <ProjectScreen projectId={projectId} parentDomain={parentDomain} />;
}
