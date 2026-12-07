"use client";

import { useEffect, useState } from "react";

export function HealthStatus() {
  const [status, setStatus] = useState("…");

  useEffect(() => {
    fetch("/api/health")
      .then((response) => response.json())
      .then((body: { status?: string }) => setStatus(body.status ?? "不可用"))
      .catch(() => setStatus("不可用"));
  }, []);

  return <p>API {status}</p>;
}
