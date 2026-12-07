"use client";

import { useParams } from "next/navigation";
import { PortalScreen } from "@/components/portal-screen";

export default function Page() {
  const params = useParams<{ version: string }>();
  return <PortalScreen version={params.version} />;
}
