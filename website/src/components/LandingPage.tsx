"use client";

import { useState } from "react";
import { useDeviceDetector } from "@/hooks/useDeviceDetector";
import { ColonyLanding } from "./ColonyLanding";
import { DownloadHubModal } from "./DownloadHubModal";

export function LandingPage() {
  const device = useDeviceDetector();
  const [downloadModalOpen, setDownloadModalOpen] = useState(false);

  return (
    <>
      <ColonyLanding
        device={device}
        onOpenDownloadHub={() => setDownloadModalOpen(true)}
      />
      <DownloadHubModal
        open={downloadModalOpen}
        onClose={() => setDownloadModalOpen(false)}
        device={device}
      />
    </>
  );
}
