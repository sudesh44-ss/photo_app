"use client";

import { useIntersectionObserver } from "@/hooks/useIntersectionObserver";
import styles from "./BentoGrid.module.css";

interface BentoItem {
  id: string;
  spanClass: string;
  tag: string;
  title: string;
  description: string;
  chips: string[];
  accentBg: string;
  accentColor: string;
  icon: "ai" | "cloud" | "video" | "trash" | "backup";
}

const BENTO_ITEMS: readonly BentoItem[] = [
  {
    id: "on-device-ai",
    spanClass: styles.span7,
    tag: "Offline Intelligence",
    title: "100% On-Device AI Engine",
    description:
      "ML Kit Face Clustering groups People automatically, EXIF GPS maps Places offline, and SQLite FTS5 + OCR searches Latin & Devanagari text inside Receipts, Documents, and Screenshots with zero network calls.",
    chips: [
      "People Face Clustering",
      "EXIF GPS Places",
      "Offline OCR Search",
      "Receipts & Documents",
    ],
    accentBg: "rgba(165, 180, 252, 0.2)",
    accentColor: "#A5B4FC",
    icon: "ai",
  },
  {
    id: "multi-cloud",
    spanClass: styles.span5,
    tag: "Dual-Cloud Freedom",
    title: "Multi-Cloud & 1-Tap Google Takeout Vault",
    description:
      "Switch smoothly to stream-only Google Photos mode, connect multiple free 10 GB Backblaze B2 private buckets, and restore Google Takeout ZIP archives with automated EXIF & JSON timestamp recovery.",
    chips: [
      "Google Photos Stream",
      "Multi Backblaze B2 (10 GB)",
      "1-Tap Takeout ZIP Restorer",
    ],
    accentBg: "rgba(125, 211, 252, 0.2)",
    accentColor: "#7DD3FC",
    icon: "cloud",
  },
  {
    id: "video-player",
    spanClass: styles.span4,
    tag: "Media Playback",
    title: "YouTube-Style Video Experience",
    description:
      "Collapsible watch screen with instant folder filter chips (All, Camera, WhatsApp Video) and a persistent draggable floating mini-window while you browse.",
    chips: ["Folder Filter Chips", "Draggable Mini-Window"],
    accentBg: "rgba(249, 168, 212, 0.2)",
    accentColor: "#F9A8D4",
    icon: "video",
  },
  {
    id: "recycle-bin",
    spanClass: styles.span4,
    tag: "Safe Editing",
    title: "Non-Destructive Edit & Two-Way Recycle Bin",
    description:
      "Edit confidently with \"Save as New Copy\" protection while Android system trash stays synced two-way with zero ghost metadata left behind.",
    chips: ["Save as New Copy", "Zero Ghost Metadata"],
    accentBg: "rgba(110, 231, 183, 0.2)",
    accentColor: "#6EE7B7",
    icon: "trash",
  },
  {
    id: "encrypted-backup",
    spanClass: styles.span4,
    tag: "Portability",
    title: "Granular Encrypted .glimpsebackup",
    description:
      "Export portable preferences and pre-computed AI arrangement stats (~12–35 MB for 20k items) with automated retention policies when moving phones.",
    chips: ["~12–35 MB / 20k Items", "Auto-Retention"],
    accentBg: "rgba(252, 211, 77, 0.2)",
    accentColor: "#FCD34D",
    icon: "backup",
  },
];

function renderIcon(type: BentoItem["icon"], color: string) {
  switch (type) {
    case "ai":
      return (
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M12 3l1.9 5.6L19.5 10l-5.6 1.9L12 17.5l-1.9-5.6L4.5 10l5.6-1.4L12 3Z" />
          <path d="M5 19l.8 2.2L8 22l-2.2.8L5 25" transform="translate(0 -3)" />
        </svg>
      );
    case "cloud":
      return (
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M17.5 19H9a7 7 0 1 1 6.7-9h1.8a4.5 4.5 0 1 1 0 9Z" />
        </svg>
      );
    case "video":
      return (
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <rect x="2" y="5" width="20" height="14" rx="3" />
          <polygon points="10 9 16 12 10 15 10 9" />
        </svg>
      );
    case "trash":
      return (
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M3 6h18" />
          <path d="M8 6V4h8v2" />
          <path d="M19 6l-1 14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2L5 6" />
        </svg>
      );
    case "backup":
      return (
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke={color} strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
          <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10Z" />
          <path d="m9 12 2 2 4-4" />
        </svg>
      );
  }
}

export function BentoGrid() {
  const { ref, isVisible } = useIntersectionObserver<HTMLDivElement>();

  return (
    <div
      ref={ref}
      className={`${styles.bentoGrid} reveal ${isVisible ? "revealVisible" : ""}`}
    >
      {BENTO_ITEMS.map((item) => (
        <article
          key={item.id}
          className={`glassCard ${styles.bentoCard} ${item.spanClass}`}
        >
          <div>
            <div className={styles.cardHeader}>
              <span
                className={styles.iconBadge}
                style={{ background: item.accentBg }}
                aria-hidden="true"
              >
                {renderIcon(item.icon, item.accentColor)}
              </span>
              <span className={styles.tagBadge}>{item.tag}</span>
            </div>
            <h3 className={styles.cardTitle} style={{ marginTop: 18 }}>
              {item.title}
            </h3>
            <p className={styles.cardDesc}>{item.description}</p>
          </div>

          <div className={styles.chipList}>
            {item.chips.map((chip) => (
              <span key={chip} className={styles.featureChip}>
                {chip}
              </span>
            ))}
          </div>
        </article>
      ))}

      {/* Wide Privacy & Hidden Vault Spotlight */}
      <article
        id="privacy"
        className={`glassCard ${styles.bentoCard} ${styles.privacyWide} ${styles.spanFull}`}
      >
        <div className={styles.privacyInner}>
          <div>
            <span className={styles.tagBadge}>Zero-Telemetry Architecture</span>
            <h3 className={styles.cardTitle} style={{ marginTop: 14 }}>
              Isolated Hidden Vault &amp; Salted SHA-256 Protection
            </h3>
            <p className={styles.cardDesc}>
              Move sensitive photos and folders out of public Android MediaStore
              into sandboxed internal storage gated by salted SHA-256 locks,
              with optional Hide App in Recents and pure AMOLED #000000
              efficiency.
            </p>
          </div>

          <div className={styles.statStrip}>
            <div className={styles.statBox}>
              <div className={styles.statVal}>0 B</div>
              <div className={styles.statLbl}>Telemetry Sent</div>
            </div>
            <div className={styles.statBox}>
              <div className={styles.statVal}>10 GB+</div>
              <div className={styles.statLbl}>Per B2 Bucket</div>
            </div>
            <div className={styles.statBox}>
              <div className={styles.statVal}>60 fps</div>
              <div className={styles.statLbl}>Liquid Glass UI</div>
            </div>
          </div>
        </div>
      </article>
    </div>
  );
}
