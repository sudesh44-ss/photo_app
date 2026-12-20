"use client";

import { RELEASE_VERSION } from "@/data/releases";
import type { DeviceInfo } from "@/hooks/useDeviceDetector";
import { useIntersectionObserver } from "@/hooks/useIntersectionObserver";
import { DownloadHubContent } from "./DownloadHubContent";
import styles from "./FeatureShowcase.module.css";

interface DownloadSectionProps {
  device: DeviceInfo;
}

export function DownloadSection({ device }: DownloadSectionProps) {
  const { ref, isVisible } = useIntersectionObserver<HTMLElement>();

  return (
    <section
      id="download"
      ref={ref}
      className={`${styles.section} reveal ${isVisible ? "revealVisible" : ""}`}
    >
      <div className="container">
        <div className={styles.sectionHeader}>
          <span className={styles.eyebrow}>Direct APK Distribution</span>
          <h2 className={styles.heading}>
            Get Glimpse {RELEASE_VERSION} for your Android device.
          </h2>
          <p className={styles.subtitle}>
            Choose your device&apos;s exact CPU architecture for the smallest
            footprint, or pick the Universal APK for instant plug-and-play
            compatibility.
          </p>
        </div>

        <div className="glassCard" style={{ padding: "24px" }}>
          <DownloadHubContent device={device} />
        </div>
      </div>
    </section>
  );
}
