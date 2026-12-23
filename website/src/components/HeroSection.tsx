"use client";

import Link from "next/link";
import type { DeviceInfo } from "@/hooks/useDeviceDetector";
import { GITHUB_REPO_URL, MIN_ANDROID_VERSION, RELEASE_VERSION } from "@/data/releases";
import { GlimpseLogo } from "./GlimpseLogo";
import { OrbitalHeroRing } from "./OrbitalHeroRing";
import { PhoneMockup } from "./PhoneMockup";
import styles from "./HeroSection.module.css";

interface HeroSectionProps {
  device: DeviceInfo;
  onOpenDownloadHub: () => void;
}

export function HeroSection({ device, onOpenDownloadHub }: HeroSectionProps) {
  return (
    <section id="top" className={styles.heroSection}>
      <div className={`container ${styles.heroGrid}`}>
        <div className={styles.copyCol}>
          <div className={styles.emblemStage}>
            <div className={styles.emblemHalo} aria-hidden="true" />
            <OrbitalHeroRing>
              <GlimpseLogo size={82} className={styles.emblemSvg} />
            </OrbitalHeroRing>
          </div>

          <div className={styles.launchBadge}>
            <span className={styles.badgeDot} aria-hidden="true" />
            <span>
              Flagship Launch • {RELEASE_VERSION} • {MIN_ANDROID_VERSION}
            </span>
          </div>

          <h1 className={styles.headline}>
            Your Gallery, Reimagined in Liquid Glass.
          </h1>

          <p className={styles.subheadline}>
            Glimpse is the offline-first AI Media Vault built for pure AMOLED
            #000000 contrast and frosted glass depth. Enjoy 100% on-device face
            clustering, offline OCR search, dual-cloud freedom, and zero tracking.
          </p>

          <div className={styles.trustRow}>
            <span className={styles.trustPill}>✦ 100% On-Device AI</span>
            <span className={styles.trustPill}>✦ Zero Cloud Tracking</span>
            <span className={styles.trustPill}>✦ AMOLED Dark &amp; Light</span>
          </div>

          <div className={styles.ctaGroup}>
            <button
              type="button"
              className={styles.primaryCta}
              onClick={onOpenDownloadHub}
            >
              <svg
                width="18"
                height="18"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2.3"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M12 3v12m0 0-4-4m4 4 4-4" />
                <path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2" />
              </svg>
              <span>Download for Android ({RELEASE_VERSION})</span>
            </button>

            <a href="#features" className={styles.secondaryCta}>
              <span>Explore Features</span>
              <span aria-hidden="true">→</span>
            </a>

            <Link href="/releases" className={styles.secondaryCta}>
              <span>Changelog</span>
            </Link>

            <a
              href={`${GITHUB_REPO_URL}/releases`}
              target="_blank"
              rel="noopener noreferrer"
              className={styles.secondaryCta}
            >
              <span>GitHub ↗</span>
            </a>
          </div>

          <Link
            href="/releases"
            style={{
              fontSize: "0.82rem",
              fontWeight: 600,
              color: "#60a5fa",
              textDecoration: "none",
            }}
          >
            View Past APKs &amp; Full Changelog →
          </Link>

          <p className={styles.deviceHint}>
            {device.ready ? (
              device.platform === "android" ? (
                <>
                  Detected <strong>{device.deviceLabel}</strong> — recommended
                  build: <strong>{device.recommendedAbi}</strong>
                </>
              ) : (
                <>
                  Viewing on <strong>{device.deviceLabel}</strong> — click{" "}
                  <strong>Download</strong> for instant QR scan or all 5 ABI
                  APKs.
                </>
              )
            ) : (
              "Multi-ABI signed release APKs available for every Android architecture."
            )}
          </p>
        </div>

        <div className={styles.mockupCol}>
          <PhoneMockup />
        </div>
      </div>
    </section>
  );
}
