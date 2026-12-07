"use client";

import { useParams } from "next/navigation";
import { VersionScreen } from "@/components/version-screen";

export default function Page() {
  const params = useParams<{ projectId: string; versionId: string }>();
  return <VersionScreen projectId={params.projectId} versionId={params.versionId} />;
}
