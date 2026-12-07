"use client";

import { useParams } from "next/navigation";
import { ProjectScreen } from "@/components/project-screen";

export default function Page() {
  const params = useParams<{ projectId: string }>();
  return <ProjectScreen projectId={params.projectId} />;
}
