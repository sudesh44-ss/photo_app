"use client";

import { RELEASE_VERSION } from "@/data/releases";
import type { DeviceInfo } from "@/hooks/useDeviceDetector";
import styles from "./StickyMobilePill.module.css";

interface StickyMobilePillProps {
  device: DeviceInfo;
  onOpenDownloadHub: () => void;
}

export function StickyMobilePill({
  device,
  onOpenDownloadHub,
}: StickyMobilePillProps) {
  return (
    <div className={styles.stickyWrap}>
      <div className={styles.pill}>
        <div className={styles.labelGroup}>
          <span className={styles.pillTitle}>Glimpse {RELEASE_VERSION}</span>
          <span className={styles.pillSub}>
            {device.ready ? `${device.recommendedAbi} APK` : "Signed Android APK"}
          </span>
        </div>

        <button
          type="button"
          className={styles.pillBtn}
          onClick={onOpenDownloadHub}
        >
          Download APK
        </button>
      </div>
    </div>
  );
}
