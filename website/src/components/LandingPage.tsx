"use client";

import { useState } from "react";
import { useDeviceDetector } from "@/hooks/useDeviceDetector";
import { ThemeProvider } from "@/hooks/useTheme";
import { DownloadHubModal } from "./DownloadHubModal";
import { DownloadSection } from "./DownloadSection";
import { FeatureShowcase } from "./FeatureShowcase";
import { HeroSection } from "./HeroSection";
import { Navbar } from "./Navbar";
import { PrivacyFooter } from "./PrivacyFooter";
import { StickyMobilePill } from "./StickyMobilePill";

export function LandingPage() {
  const device = useDeviceDetector();
  const [downloadModalOpen, setDownloadModalOpen] = useState(false);

  return (
    <ThemeProvider>
      <Navbar onOpenDownloadHub={() => setDownloadModalOpen(true)} />
      <main>
        <HeroSection
          device={device}
          onOpenDownloadHub={() => setDownloadModalOpen(true)}
        />
        <FeatureShowcase />
        <DownloadSection device={device} />
      </main>
      <PrivacyFooter />
      <StickyMobilePill
        device={device}
        onOpenDownloadHub={() => setDownloadModalOpen(true)}
      />
      <DownloadHubModal
        open={downloadModalOpen}
        onClose={() => setDownloadModalOpen(false)}
        device={device}
      />
    </ThemeProvider>
  );
}
