"use client";

import { useEffect } from "react";
import { RELEASE_VERSION } from "@/data/releases";
import type { DeviceInfo } from "@/hooks/useDeviceDetector";
import { DownloadHubContent } from "./DownloadHubContent";
import { GlimpseLogo } from "./GlimpseLogo";
import styles from "./DownloadHubModal.module.css";

interface DownloadHubModalProps {
  open: boolean;
  onClose: () => void;
  device: DeviceInfo;
}

export function DownloadHubModal({
  open,
  onClose,
  device,
}: DownloadHubModalProps) {
  useEffect(() => {
    if (!open) return;

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    window.addEventListener("keydown", onKeyDown);

    return () => {
      document.body.style.overflow = prevOverflow;
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      className={styles.backdrop}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      role="dialog"
      aria-modal="true"
      aria-labelledby="download-hub-modal-title"
    >
      <div className={styles.modal}>
        <div className={styles.modalHeader}>
          <div className={styles.modalTitleWrap}>
            <GlimpseLogo size={36} />
            <div>
              <h2 id="download-hub-modal-title" className={styles.modalTitle}>
                Download Glimpse {RELEASE_VERSION}
              </h2>
              <p className={styles.modalSub}>
                Official Multi-ABI Signed Android Release Hub
              </p>
            </div>
          </div>

          <button
            type="button"
            className={styles.closeBtn}
            onClick={onClose}
            aria-label="Close download modal"
          >
            ✕
          </button>
        </div>

        <DownloadHubContent device={device} />
      </div>
    </div>
  );
}
