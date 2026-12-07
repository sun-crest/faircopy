"use client";

import { useParams } from "next/navigation";
import { PageScreen } from "@/components/page-screen";

export default function Page() {
  const params = useParams<{ projectId: string; versionId: string; pageId: string }>();
  return (
    <PageScreen
      projectId={params.projectId}
      versionId={params.versionId}
      pageId={params.pageId}
    />
  );
}
