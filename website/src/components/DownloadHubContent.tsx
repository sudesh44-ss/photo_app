"use client";

import { useState } from "react";
import {
  INSTALL_STEPS,
  MIN_ANDROID_VERSION,
  type AbiVariant,
} from "@/data/releases";
import type { DeviceInfo } from "@/hooks/useDeviceDetector";
import { useGitHubReleases } from "@/hooks/useGitHubReleases";
import { QrCodeCard } from "./QrCodeCard";
import styles from "./DownloadHubContent.module.css";

interface DownloadHubContentProps {
  device: DeviceInfo;
}

export function DownloadHubContent({ device }: DownloadHubContentProps) {
  const { latestVersion, latestDate, latestAssets } = useGitHubReleases();
  const [copiedId, setCopiedId] = useState<AbiVariant | null>(null);
  const [manualQrAbi, setManualQrAbi] = useState<AbiVariant | null>(null);
  const [guideOpen, setGuideOpen] = useState(false);
  const [showAllBuilds, setShowAllBuilds] = useState(false);

  if (latestAssets.length === 0) {
    return (
      <div className={styles.hubWrap}>
        <div className={styles.topBanner}>
          <div className={styles.bannerCopy}>
            <span className={styles.detectedPill}>
              <span>Release {latestVersion}</span>
            </span>
            <h3 className={styles.bannerTitle}>APKs releasing soon</h3>
            <p className={styles.bannerText}>
              Signed builds for {latestVersion} are being finalized and will be available for download shortly.
            </p>
          </div>
        </div>
      </div>
    );
  }

  const recommendedAbiId = device.ready
    ? device.recommendedAbi
    : (latestAssets.find((a) => a.recommended)?.id ?? latestAssets[0].id);
  const visibleAssets = showAllBuilds
    ? latestAssets
    : latestAssets.filter((a) => a.id === recommendedAbiId);
  const otherAssets = latestAssets.filter((a) => a.id !== recommendedAbiId);
  const otherLabels = otherAssets.map((a) => a.label.split(" ")[0]).join(", ");

  const qrAbi = manualQrAbi ?? device.recommendedAbi;
  const qrAsset =
    latestAssets.find((a) => a.id === qrAbi) ?? latestAssets[0];

  const showQrOnDesktop = device.ready && !device.isMobile;

  const handleCopySha = async (abi: AbiVariant, sha256: string) => {
    try {
      await navigator.clipboard.writeText(sha256);
      setCopiedId(abi);
      window.setTimeout(() => {
        setCopiedId((curr) => (curr === abi ? null : curr));
      }, 2200);
    } catch {
      // Clipboard blocked in non-HTTPS contexts
    }
  };

  return (
    <div className={styles.hubWrap}>
      {/* Smart Device Banner + Desktop QR Code */}
      <div
        className={`${styles.topBanner} ${
          showQrOnDesktop ? styles.topBannerDesktop : ""
        }`}
      >
        <div className={styles.bannerCopy}>
          <span className={styles.detectedPill}>
            <span>
              {device.ready
                ? `Detected: ${device.deviceLabel}`
                : "Multi-ABI Release Hub"}
            </span>
          </span>
          <h3 className={styles.bannerTitle}>
            {device.platform === "android"
              ? `Best Match: ${device.recommendedAbi} (${latestVersion})`
              : "Scan QR on Android or Download Signed APK Directly"}
          </h3>
          <p className={styles.bannerText}>
            {device.desktopHint
              ? device.desktopHint
              : `Signed release builds for ${MIN_ANDROID_VERSION} (${latestDate}). Every APK is R8-minified, Play-Protect clean, and verifiable via its SHA-256 checksum below.`}
          </p>
        </div>

        {showQrOnDesktop && (
          <div className={styles.qrSlot}>
            <QrCodeCard url={qrAsset.downloadUrl} label={qrAsset.label} />
          </div>
        )}
      </div>

      {/* 5 Multi-ABI Release Builds (collapsed to Recommended by default) */}
      <div className={styles.abiList}>
        {visibleAssets.map((asset) => {
          const isDeviceRecommended = asset.id === recommendedAbiId;

          return (
            <div
              key={asset.id}
              className={`${styles.abiCard} ${
                isDeviceRecommended ? styles.abiCardRecommended : ""
              }`}
            >
              <div className={styles.abiInfo}>
                <div className={styles.abiTitleRow}>
                  <span className={styles.abiTitle}>{asset.label}</span>
                  {(isDeviceRecommended || asset.badge) && (
                    <span
                      className={`${styles.abiBadge} ${
                        isDeviceRecommended ? styles.abiBadgeRec : ""
                      }`}
                    >
                      {isDeviceRecommended ? device.badgeLabel : asset.badge}
                    </span>
                  )}
                </div>

                <div className={styles.abiMeta}>
                  <code className={styles.fileCode}>{asset.fileName}</code>
                  <span>• {latestVersion}</span>
                  <span>• {asset.sizeLabel}</span>
                </div>

                <p className={styles.abiDesc}>{asset.architectureNote}</p>

                <div className={styles.shaRow}>
                  <code className={styles.shaHash} title={asset.sha256}>
                    SHA-256: {asset.sha256.slice(0, 16)}…{asset.sha256.slice(-10)}
                  </code>
                  <button
                    type="button"
                    className={styles.copyBtn}
                    onClick={() => handleCopySha(asset.id, asset.sha256)}
                  >
                    {copiedId === asset.id ? "✓ Copied" : "Copy SHA-256"}
                  </button>
                </div>
              </div>

              <div className={styles.abiActions}>
                {showQrOnDesktop && (
                  <button
                    type="button"
                    className={`${styles.qrSelectBtn} ${
                      qrAbi === asset.id ? styles.qrSelectBtnActive : ""
                    }`}
                    onClick={() => setManualQrAbi(asset.id)}
                  >
                    {qrAbi === asset.id ? "QR Active" : "Show QR"}
                  </button>
                )}

                <a
                  href={asset.downloadUrl}
                  download={asset.fileName}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={styles.downloadLinkBtn}
                >
                  <svg
                    width="15"
                    height="15"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2.4"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M12 3v12m0 0-4-4m4 4 4-4" />
                    <path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2" />
                  </svg>
                  <span>Download</span>
                </a>
              </div>
            </div>
          );
        })}
      </div>

      {otherAssets.length > 0 && (
        <div style={{ display: "flex", justifyContent: "center", marginTop: "14px" }}>
          <button
            type="button"
            onClick={() => setShowAllBuilds((prev) => !prev)}
            style={{
              display: "inline-flex",
              alignItems: "center",
              gap: "8px",
              border: "1px solid var(--hairline-strong, rgba(255,255,255,0.2))",
              background: "var(--pill-bg, rgba(255,255,255,0.06))",
              color: "var(--text-primary)",
              borderRadius: "999px",
              padding: "9px 18px",
              fontSize: "0.82rem",
              fontWeight: 600,
              cursor: "pointer",
            }}
          >
            {showAllBuilds ? (
              <span>Hide other architectures ↑</span>
            ) : (
              <span>
                Show other architectures ({otherAssets.length}) ↓{" "}
                <span style={{ opacity: 0.65, fontWeight: 500 }}>({otherLabels})</span>
              </span>
            )}
          </button>
        </div>
      )}

      {/* Collapsible 3-Step Quick Install Guide */}
      <div className={styles.guideCard}>
        <button
          type="button"
          className={styles.guideToggle}
          onClick={() => setGuideOpen((prev) => !prev)}
          aria-expanded={guideOpen}
        >
          <span>3-Step Quick Install Guide (“Allow from this source”)</span>
          <span aria-hidden="true">{guideOpen ? "−" : "+"}</span>
        </button>

        {guideOpen && (
          <div className={styles.guideSteps}>
            {INSTALL_STEPS.map((item) => (
              <div key={item.step} className={styles.stepItem}>
                <span className={styles.stepNum}>STEP {item.step}</span>
                <span className={styles.stepTitle}>{item.title}</span>
                <p className={styles.stepDesc}>{item.description}</p>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
