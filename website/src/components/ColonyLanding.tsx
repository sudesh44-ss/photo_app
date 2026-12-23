"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import gsap from "gsap";
import { ScrollTrigger } from "gsap/ScrollTrigger";
import { GITHUB_REPO_URL, RELEASE_VERSION } from "@/data/releases";
import type { DeviceInfo } from "@/hooks/useDeviceDetector";
import { useTheme } from "@/hooks/useTheme";
import { DownloadHubContent } from "./DownloadHubContent";
import { GlimpseLogo } from "./GlimpseLogo";
import { ScreenshotMarquee } from "./ScreenshotMarquee";
import { SwarmCanvas } from "./SwarmCanvas";
import styles from "./ColonyLanding.module.css";

interface ColonyLandingProps {
  device: DeviceInfo;
  onOpenDownloadHub: () => void;
}

const TASKS = [
  {
    id: "otp",
    prompt: "Find that OTP or payment receipt from last month.",
    sources: ["Screenshots", "Downloads", "WhatsApp"],
    resultTitle: "14 receipts & OTPs matched locally",
    resultMeta: "Indexed offline with on-device OCR • 0 bytes sent out",
    actionLabel: "Approve & Open Results",
    previews: [
      { label: "UPI ₹1,240 • Paid", tag: "Matched" },
      { label: "OTP 482910 • SBI", tag: "Screenshots" },
      { label: "Invoice_Dec.pdf", tag: "Downloads" },
    ],
  },
  {
    id: "faces",
    prompt: "Group all photos of my friends across WhatsApp & Camera.",
    sources: ["Camera", "WhatsApp", "Screenshots"],
    resultTitle: "6 people clusters ready to review",
    resultMeta: "Grouped via local ML Kit + GhostFaceNetV2 embeddings",
    actionLabel: "Approve & Preview Clusters",
    previews: [
      { label: "Friends Group", tag: "142 photos" },
      { label: "Family & Mom", tag: "89 photos" },
      { label: "College Trip", tag: "64 photos" },
    ],
  },
  {
    id: "cleanup",
    prompt: "Clean 6 GB of duplicates without touching originals.",
    sources: ["Duplicates", "Old Media", "Large Videos"],
    resultTitle: "6.2 GB queued for Recycle Bin",
    resultMeta: "Originals stay untouched • 30-day safe recovery window",
    actionLabel: "Approve & Move to Trash",
    previews: [
      { label: "Exact Duplicates", tag: "1.8 GB" },
      { label: "Similar Bursts", tag: "2.1 GB" },
      { label: "Old Large Videos", tag: "2.3 GB" },
    ],
  },
] as const;

const PILLARS = [
  {
    id: "ocr",
    label: "Offline OCR & Search",
    title: "Find receipts, OTPs, and notes in milliseconds.",
    desc: "Every screenshot and document is indexed directly inside your phone's local SQLite database. Search by partial text, homoglyph-tolerant OCR, folder name, or date—even in airplane mode.",
    stat: "0 ms",
    statLabel: "Network latency. Search runs 100% locally.",
  },
  {
    id: "faces",
    label: "On-Device Face Clustering",
    title: "Automatically groups People across every folder.",
    desc: "Using local ML Kit detection and GhostFaceNetV2 vectors, Glimpse organizes friends and family across Camera, WhatsApp, and Screenshots without uploading a single face embedding.",
    stat: "100%",
    statLabel: "Private face vectors stored only on your device.",
  },
  {
    id: "space",
    label: "Space Manager & Safety",
    title: "Reclaim space safely with Suspicious Mode alerts.",
    desc: "Review exact duplicates, similar bursts, and oversized videos with Day/Week/Month/Year pinch-to-zoom grouping—while magic-byte checks and Suspicious Mode flag disguised files with exact paths.",
    stat: "2-Tier",
    statLabel: "Always-on baseline + deep heuristic protection.",
  },
] as const;

const FAQS = [
  {
    q: "Does Glimpse upload my photos or OCR text to any server?",
    a: "No. OCR indexing, face clustering, duplicate detection, and security scanning run entirely on-device. Cloud backups (Google Photos / Backblaze B2) only happen if you explicitly configure them.",
  },
  {
    q: "Which APK should I download?",
    a: "Use the highlighted recommendation in the Download Hub below—most modern Android phones use arm64-v8a. If unsure, choose the Universal APK for guaranteed compatibility.",
  },
  {
    q: "What happens if I use Space Manager cleanup?",
    a: "Glimpse always shows a clear confirmation preview first and moves items to the Recycle Bin instead of deleting originals immediately.",
  },
  {
    q: "How does Suspicious Mode protect my gallery?",
    a: "Even when OFF, baseline magic-byte validation checks for disguised executables/archives renamed to media extensions. Turning Suspicious Mode ON adds trailing-data, double-extension, and hidden heavy file alerts with exact file locations.",
  },
] as const;

export function ColonyLanding({ device, onOpenDownloadHub }: ColonyLandingProps) {
  const { theme, toggleTheme, skin, setSkin } = useTheme();
  const rootRef = useRef<HTMLDivElement | null>(null);
  const [menuOpen, setMenuOpen] = useState(false);
  const [activeTaskIdx, setActiveTaskIdx] = useState(0);
  const [taskPhase, setTaskPhase] = useState<"scanning" | "preparing" | "ready">("ready");
  const [approvedTaskId, setApprovedTaskId] = useState<string | null>(null);
  const [activePillarIdx, setActivePillarIdx] = useState(0);
  const [shareModalOpen, setShareModalOpen] = useState(false);

  const activeTask = TASKS[activeTaskIdx];
  const activePillar = PILLARS[activePillarIdx];

  const handleSelectTask = (idx: number) => {
    setActiveTaskIdx(idx);
    setApprovedTaskId(null);
    setTaskPhase("scanning");
  };

  useEffect(() => {
    if (taskPhase === "scanning") {
      const t = window.setTimeout(() => setTaskPhase("preparing"), 420);
      return () => window.clearTimeout(t);
    }
    if (taskPhase === "preparing") {
      const t = window.setTimeout(() => setTaskPhase("ready"), 420);
      return () => window.clearTimeout(t);
    }
  }, [taskPhase]);

  useEffect(() => {
    const prefersReduced =
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (prefersReduced || !rootRef.current) return;

    gsap.registerPlugin(ScrollTrigger);
    const ctx = gsap.context(() => {
      gsap.from("[data-hero-reveal]", {
        y: 26,
        opacity: 0,
        duration: 0.85,
        stagger: 0.1,
        ease: "power3.out",
        clearProps: "transform",
      });

      gsap.utils.toArray<HTMLElement>("[data-scroll-reveal]").forEach((el) => {
        gsap.from(el, {
          y: 28,
          opacity: 0,
          duration: 0.78,
          ease: "power2.out",
          clearProps: "transform",
          scrollTrigger: {
            trigger: el,
            start: "top 86%",
            once: true,
          },
        });
      });
    }, rootRef);

    return () => ctx.revert();
  }, []);

  const statusText =
    taskPhase === "scanning"
      ? "Scanning locally…"
      : taskPhase === "preparing"
      ? "Preparing preview…"
      : "Ready. Waiting for your decision.";

  return (
    <div ref={rootRef} className={styles.page}>
      <SwarmCanvas />

      {/* Minimal single-row editorial header */}
      <header className={styles.header}>
        <div className={styles.headerInner}>
          <a href="#top" className={styles.brand}>
            <GlimpseLogo size={28} />
            <span>Glimpse</span>
          </a>

          <div className={styles.headerActions}>
            <button type="button" className={styles.ctaMini} onClick={onOpenDownloadHub}>
              <span className={styles.ctaLong}>Download APK</span>
              <span className={styles.ctaShort}>APK</span>
            </button>
            <button
              type="button"
              className={styles.iconBtn}
              onClick={toggleTheme}
              aria-label={theme === "dark" ? "Switch to warm parchment Light mode" : "Switch to editorial Dark mode"}
            >
              {theme === "dark" ? (
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" aria-hidden="true">
                  <circle cx="12" cy="12" r="4" />
                  <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
                </svg>
              ) : (
                <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" aria-hidden="true">
                  <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
                </svg>
              )}
            </button>
            <button
              type="button"
              className={`${styles.iconBtn} ${styles.menuBtn}`}
              onClick={() => setMenuOpen(true)}
              aria-label="Open menu"
            >
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
                <path d="M4 7h16M4 12h16M4 17h16" />
              </svg>
            </button>
          </div>
        </div>
      </header>

      {menuOpen && (
        <div className={styles.drawerBackdrop}>
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
            <span className={styles.brand}>
              <GlimpseLogo size={28} />
              <span>Glimpse</span>
            </span>
            <button type="button" className={styles.iconBtn} onClick={() => setMenuOpen(false)} aria-label="Close menu">
              ✕
            </button>
          </div>
          <div className={styles.drawerLinks}>
            <a href="#how-it-works" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>How It Works</a>
            <a href="#features" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>Features</a>
            <a href="#privacy" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>Privacy</a>
            <a href="#download" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>Download</a>
            <Link href="/releases" className={styles.drawerLink} onClick={() => setMenuOpen(false)}>Releases</Link>
          </div>
          <div style={{ display: "flex", flexDirection: "column", gap: "12px" }}>
            <div
              style={{
                display: "grid",
                gridTemplateColumns: "1fr 1fr",
                gap: "6px",
                padding: "4px",
                borderRadius: "999px",
                border: "1px solid var(--hairline)",
                background: "var(--bg-elevated)",
              }}
            >
              <button
                type="button"
                onClick={() => setSkin("editorial")}
                style={{
                  border: 0,
                  borderRadius: "999px",
                  padding: "9px 14px",
                  fontSize: "0.82rem",
                  fontWeight: 600,
                  cursor: "pointer",
                  background: skin === "editorial" ? "var(--text-primary)" : "transparent",
                  color: skin === "editorial" ? "var(--bg-canvas)" : "var(--text-secondary)",
                }}
              >
                Editorial Style
              </button>
              <button
                type="button"
                onClick={() => setSkin("app")}
                style={{
                  border: 0,
                  borderRadius: "999px",
                  padding: "9px 14px",
                  fontSize: "0.82rem",
                  fontWeight: 600,
                  cursor: "pointer",
                  background: skin === "app" ? "var(--text-primary)" : "transparent",
                  color: skin === "app" ? "var(--bg-canvas)" : "var(--text-secondary)",
                }}
              >
                App Liquid Glass
              </button>
            </div>
            <button
              type="button"
              className={styles.btnPrimary}
              style={{ justifyContent: "center" }}
              onClick={() => {
                setMenuOpen(false);
                onOpenDownloadHub();
              }}
            >
              Download APK ({RELEASE_VERSION})
            </button>
          </div>
        </div>
      )}

      <main id="top">
        {/* 1. Hero Stage */}
        <section className={styles.hero}>
          <div className={styles.heroWatermark} aria-hidden="true">
            <GlimpseLogo size={480} />
          </div>
          <div className={styles.heroInner}>
            <span className={styles.eyebrow} data-hero-reveal>
              <span className={styles.dot} />
              AI that works inside your phone.
            </span>
            <h1 className={`${styles.serifHeading} ${styles.heroTitle}`} data-hero-reveal>
              What if your gallery worked <em>100% offline?</em>
            </h1>
            <p className={styles.heroSubtitle} data-hero-reveal>
              Glimpse organizes your photos, screenshots, and receipts locally—with zero cloud uploads.
            </p>
            <div className={styles.heroCtas} data-hero-reveal>
              <button type="button" className={styles.btnPrimary} onClick={onOpenDownloadHub}>
                Download APK
              </button>
              <a href="#how-it-works" className={styles.btnGhost}>
                Explore
              </a>
              <Link href="/releases" className={styles.btnGhost}>
                Changelog
              </Link>
            </div>
            <div className={styles.scrollCue} data-hero-reveal>
              <span>Scroll</span>
              <span className={styles.scrollLine} />
            </div>
          </div>
        </section>

        {/* 2. Interactive "Pick a request & watch Glimpse work" Stage */}
        <section id="how-it-works" className={styles.section}>
          <div className={styles.inner} data-scroll-reveal>
            <span className={styles.eyebrow}>Interactive Preview</span>
            <h2 className={`${styles.serifHeading} ${styles.sectionTitle}`}>
              Pick a request &amp; watch <em>Glimpse work.</em>
            </h2>
            <p className={styles.sectionLead}>
              Choose a real-world gallery task below. Everything flows inside your phone—never through a remote API.
            </p>

            <div className={styles.promptGrid}>
              {TASKS.map((task, idx) => (
                <button
                  key={task.id}
                  type="button"
                  onClick={() => handleSelectTask(idx)}
                  className={`${styles.promptCard} ${idx === activeTaskIdx ? styles.promptCardActive : ""}`}
                >
                  <span className={styles.promptIndex}>0{idx + 1}</span>
                  <span className={styles.promptText}>&ldquo;{task.prompt}&rdquo;</span>
                </button>
              ))}
            </div>

            <div className={styles.stagePanel}>
              <div className={styles.stageCol}>
                <span className={styles.stageLabel}>Source Files</span>
                <div className={styles.sourceChips}>
                  {activeTask.sources.map((src) => (
                    <span key={src} className={styles.chip}>{src}</span>
                  ))}
                </div>
              </div>

              <span className={styles.stageArrow} aria-hidden="true">
                <svg className={styles.flowSvg} viewBox="0 0 44 20" fill="none">
                  <path d="M0 10 H42" className={styles.flowPath} />
                  <circle cx="0" cy="10" r="3" fill="currentColor">
                    <animate attributeName="cx" from="2" to="42" dur={taskPhase === "ready" ? "2s" : "0.65s"} repeatCount="indefinite" />
                  </circle>
                </svg>
              </span>

              <div className={styles.engineBox}>
                <span className={styles.stageLabel}>Local Engine Canvas</span>
                <div className={`${styles.engineRing} ${taskPhase !== "ready" ? styles.engineRingFast : ""}`} />
                <div className={styles.engineStatus}>{statusText}</div>
                <div className={styles.enginePulseBar}>
                  <div className={styles.enginePulseFill} />
                </div>
              </div>

              <span className={styles.stageArrow} aria-hidden="true">
                <svg className={styles.flowSvg} viewBox="0 0 44 20" fill="none">
                  <path d="M0 10 H42" className={styles.flowPath} />
                  <circle cx="0" cy="10" r="3" fill="currentColor">
                    <animate attributeName="cx" from="2" to="42" dur={taskPhase === "ready" ? "2s" : "0.65s"} repeatCount="indefinite" />
                  </circle>
                </svg>
              </span>

              <div className={styles.resultCard}>
                <span className={styles.stageLabel}>Result Card</span>
                <div className={styles.resultTitle} style={{ marginTop: "6px" }}>
                  {activeTask.resultTitle}
                </div>
                <div className={styles.resultMeta}>{activeTask.resultMeta}</div>
                <div className={styles.previewStack}>
                  {activeTask.previews.map((item) => (
                    <div key={item.label} className={styles.previewRow}>
                      <span>{item.label}</span>
                      <span className={styles.previewTag}>{item.tag}</span>
                    </div>
                  ))}
                </div>
                <button
                  type="button"
                  className={`${styles.approveBtn} ${approvedTaskId === activeTask.id ? styles.approveBtnDone : ""}`}
                  onClick={() => setApprovedTaskId(activeTask.id)}
                >
                  {approvedTaskId === activeTask.id ? "✓ Approved locally" : activeTask.actionLabel}
                </button>
              </div>
            </div>
          </div>
        </section>

        {/* 2.5 Infinite Screenshot Marquee */}
        <ScreenshotMarquee />

        {/* 3. Focused Features (Only 3 Core Pillars + Much More) */}
        <section id="features" className={styles.section}>
          <div className={styles.inner} data-scroll-reveal>
            <span className={styles.eyebrow}>Core Pillars</span>
            <h2 className={`${styles.serifHeading} ${styles.sectionTitle}`}>
              Three things, done <em>exceptionally well.</em>
            </h2>

            <div className={styles.pillarTabs} role="tablist" aria-label="Core features">
              {PILLARS.map((pillar, idx) => (
                <button
                  key={pillar.id}
                  type="button"
                  role="tab"
                  aria-selected={idx === activePillarIdx}
                  onClick={() => setActivePillarIdx(idx)}
                  className={`${styles.pillarTab} ${idx === activePillarIdx ? styles.pillarTabActive : ""}`}
                >
                  {pillar.label}
                </button>
              ))}
            </div>

            <div key={activePillar.id} className={styles.pillarCard}>
              <div>
                <h3 className={`${styles.serifHeading} ${styles.pillarHeadline}`}>
                  {activePillar.title}
                </h3>
                <p className={styles.pillarDesc}>{activePillar.desc}</p>
              </div>
              <div className={styles.pillarStatBox}>
                {activePillar.id === "ocr" && (
                  <>
                    <div style={{ display: "flex", alignItems: "baseline", justifyContent: "space-between", gap: "8px" }}>
                      <span className={styles.pillarStatNum}>{activePillar.stat}</span>
                      <span className={styles.previewTag}>LOCAL SQLITE</span>
                    </div>
                    <div className={styles.ocrMockSearch}>
                      <span>&ldquo;UPI&rdquo;</span>
                      <span style={{ opacity: 0.6 }}>⌕</span>
                    </div>
                    <div className={styles.previewRow} style={{ marginTop: "4px" }}>
                      <span>SBI OTP • 482910</span>
                      <span className={styles.previewTag}>OCR</span>
                    </div>
                    <div className={styles.previewRow}>
                      <span>Swiggy Bill • ₹410</span>
                      <span className={styles.previewTag}>Receipt</span>
                    </div>
                  </>
                )}
                {activePillar.id === "faces" && (
                  <>
                    <div style={{ display: "flex", alignItems: "baseline", justifyContent: "space-between" }}>
                      <span className={styles.pillarStatNum}>{activePillar.stat}</span>
                      <span className={styles.previewTag}>ON-DEVICE</span>
                    </div>
                    <div className={styles.avatarStack}>
                      <span className={styles.avatarDisc} style={{ background: "#a04e2b" }} title="Mom">M</span>
                      <span className={styles.avatarDisc} style={{ background: "#2e6b56" }} title="Friends">F</span>
                      <span className={styles.avatarDisc} style={{ background: "#6b5344" }} title="Self">S</span>
                      <span className={styles.avatarDisc} style={{ background: "#8c6b2e" }} title="Work">W</span>
                    </div>
                    <span style={{ fontSize: "0.8rem", color: "var(--text-secondary)", marginTop: "4px" }}>
                      Mom (89) • Friends (142) • Self (210)
                    </span>
                  </>
                )}
                {activePillar.id === "space" && (
                  <>
                    <div style={{ display: "flex", alignItems: "center", gap: "16px" }}>
                      <svg width="68" height="68" viewBox="0 0 68 68" aria-hidden="true">
                        <circle cx="34" cy="34" r="26" fill="none" stroke="var(--hairline)" strokeWidth="8" />
                        <circle
                          cx="34"
                          cy="34"
                          r="26"
                          fill="none"
                          stroke="var(--accent-sage)"
                          strokeWidth="8"
                          strokeDasharray="112 164"
                          strokeLinecap="round"
                          transform="rotate(-90 34 34)"
                        />
                      </svg>
                      <div>
                        <div style={{ fontFamily: "var(--font-serif), Georgia, serif", fontSize: "1.9rem", lineHeight: 1, color: "var(--accent-clay)" }}>
                          6.4 GB
                        </div>
                        <div style={{ fontSize: "0.78rem", color: "var(--text-secondary)", marginTop: "4px" }}>
                          Freeable safely
                        </div>
                      </div>
                    </div>
                    <div className={styles.previewRow} style={{ marginTop: "6px" }}>
                      <span>Suspicious Mode Guard</span>
                      <span className={styles.previewTag}>2-Tier</span>
                    </div>
                  </>
                )}
                <span style={{ fontSize: "0.82rem", color: "var(--text-secondary)", marginTop: "4px" }}>
                  {activePillar.statLabel}
                </span>
              </div>
            </div>

            <div className={styles.morePillWrap}>
              <Link href="/releases" className={styles.morePill}>
                + Voice Memos, Fluid Video Player, Encrypted Vault, 29+ Fonts, 24+ Languages &amp; much more →
              </Link>
            </div>
          </div>
        </section>

        {/* 4. "AI organizes. You decide." & Local-First Boundary Diagram */}
        <section id="privacy" className={styles.section}>
          <div className={styles.inner} data-scroll-reveal>
            <h2 className={`${styles.serifHeading} ${styles.pauseHeading}`}>
              AI organizes. <em>You decide.</em>
            </h2>
            <p className={styles.pauseSub}>
              Every scan, cluster, and cleanup stays behind your device&apos;s hardware boundary until you approve it.
            </p>

            <div className={styles.boundaryGrid}>
              <div className={styles.phoneZone}>
                <span className={styles.eyebrow} style={{ marginBottom: "6px" }}>
                  <span className={styles.dot} />
                  Your Phone (Strict Boundary)
                </span>
                <p style={{ fontSize: "0.88rem", color: "var(--text-secondary)" }}>
                  Media never leaves your internal storage during analysis.
                </p>
                <div className={styles.nodeGrid}>
                  <div className={styles.nodeBox}><span className={styles.liveDot} />Gallery &amp; MediaStore</div>
                  <div className={styles.nodeBox}><span className={styles.liveDot} />Local ML Kit &amp; GhostFaceNetV2</div>
                  <div className={styles.nodeBox}><span className={styles.liveDot} />On-Device SQLite DB</div>
                  <div className={styles.nodeBox}><span className={styles.liveDot} />Encrypted Vault</div>
                </div>
              </div>

              <div className={styles.boundaryWall} aria-hidden="true">
                <span className={styles.boundaryLockBadge} title="Strict Local Boundary">
                  <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
                    <rect x="3" y="11" width="18" height="11" rx="2" />
                    <path d="M7 11V7a5 5 0 0 1 10 0v4" />
                  </svg>
                </span>
              </div>

              <div className={styles.cloudZone}>
                <span className={styles.stageLabel}>External Cloud</span>
                <p style={{ fontSize: "0.92rem", color: "var(--text-secondary)", marginTop: "8px" }}>
                  No trackers, no telemetry, no silent photo uploads.
                </p>
                <span className={styles.zeroBadge}>0 KB uploaded</span>
              </div>
            </div>
          </div>
        </section>

        {/* 5. Seamless Editorial APK Download Hub */}
        <section id="download" className={styles.section}>
          <div className={styles.inner} data-scroll-reveal>
            <span className={styles.eyebrow}>Direct APK Distribution</span>
            <h2 className={`${styles.serifHeading} ${styles.sectionTitle}`}>
              Get Glimpse {RELEASE_VERSION} for <em>your Android device.</em>
            </h2>
            <p className={styles.sectionLead}>
              Auto-detects your architecture for the smallest footprint, with SHA-256 verification and instant QR sync.
            </p>

            <div className={styles.downloadCard}>
              <DownloadHubContent device={device} />
              <div className={styles.downloadLinks}>
                <Link href="/releases">View Past APKs &amp; Full Changelog →</Link>
                <a href={`${GITHUB_REPO_URL}/releases`} target="_blank" rel="noopener noreferrer">
                  GitHub Releases ↗
                </a>
              </div>
            </div>
          </div>
        </section>

        {/* 6. Minimal FAQ */}
        <section className={styles.section} style={{ borderBottom: "none" }}>
          <div className={styles.inner} data-scroll-reveal>
            <span className={styles.eyebrow}>Questions</span>
            <h2 className={`${styles.serifHeading} ${styles.sectionTitle}`} style={{ marginBottom: "28px" }}>
              Simple answers, <em>no fine print.</em>
            </h2>
            <div className={styles.faqList}>
              {FAQS.map((item) => (
                <details key={item.q} className={styles.faqItem}>
                  <summary>
                    <span>{item.q}</span>
                    <span aria-hidden="true" style={{ color: "var(--text-muted)" }}>+</span>
                  </summary>
                  <p className={styles.faqAnswer}>{item.a}</p>
                </details>
              ))}
            </div>
          </div>
        </section>
      </main>

      {/* Clean Footer */}
      <footer className={styles.footer}>
        <div className={styles.footerInner}>
          <span>© 2026 Glimpse — Local-First Android AI Media Vault</span>
          <div className={styles.footerLinks}>
            <Link href="/privacy">Privacy</Link>
            <Link href="/terms">Terms</Link>
            <Link href="/releases">Releases</Link>
            <Link href="/connect">Connect</Link>
            <a href={GITHUB_REPO_URL} target="_blank" rel="noopener noreferrer">GitHub</a>
            <button type="button" className={styles.footerLinkBtn} onClick={() => setShareModalOpen(true)}>
              Test Share Link
            </button>
          </div>
        </div>
      </footer>

      {shareModalOpen && (
        <div className={styles.modalBackdrop} onClick={() => setShareModalOpen(false)}>
          <div className={styles.modalCard} onClick={(e) => e.stopPropagation()}>
            <span className={styles.eyebrow}>Ephemeral Moment Link</span>
            <h3 className={`${styles.serifHeading}`} style={{ fontSize: "1.9rem", marginBottom: "10px" }}>
              Test Share Link
            </h3>
            <p style={{ fontSize: "0.9rem", color: "var(--text-secondary)", marginBottom: "18px" }}>
              In Glimpse, share links use direct peer-to-peer handshakes or local QR sessions with automatic expiry—never permanent cloud storage.
            </p>
            <code
              style={{
                display: "block",
                padding: "12px 14px",
                borderRadius: "12px",
                background: "var(--code-bg)",
                fontFamily: "var(--font-mono), monospace",
                fontSize: "0.8rem",
                marginBottom: "18px",
                wordBreak: "break-all",
              }}
            >
              glimpse://nearby?id=demo-session&amp;ttl=300
            </code>
            <div style={{ display: "flex", justifyContent: "flex-end", gap: "10px" }}>
              <button
                type="button"
                className={styles.btnGhost}
                style={{ padding: "9px 18px", fontSize: "0.82rem" }}
                onClick={() => setShareModalOpen(false)}
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
