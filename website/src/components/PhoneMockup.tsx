"use client";

import { useState, type MouseEvent } from "react";
import { useTheme } from "@/hooks/useTheme";
import { GlimpseLogo } from "./GlimpseLogo";
import styles from "./PhoneMockup.module.css";

export type MockupScreen = "home" | "people" | "watch";

const SCREENS: { id: MockupScreen; label: string }[] = [
  { id: "home", label: "Home Bento" },
  { id: "people", label: "People AI" },
  { id: "watch", label: "Video Player" },
];

export function PhoneMockup() {
  const { theme } = useTheme();
  const [activeScreen, setActiveScreen] = useState<MockupScreen>("home");
  const [tilt, setTilt] = useState({ rx: 0, ry: 0 });
  const [miniWindowOpen, setMiniWindowOpen] = useState(true);
  const [videoPlaying, setVideoPlaying] = useState(true);
  const [activeFolder, setActiveFolder] = useState("All");

  const handleMouseMove = (e: MouseEvent<HTMLDivElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const x = (e.clientX - rect.left) / rect.width - 0.5;
    const y = (e.clientY - rect.top) / rect.height - 0.5;
    setTilt({ rx: -y * 9, ry: x * 11 });
  };

  const resetTilt = () => setTilt({ rx: 0, ry: 0 });

  return (
    <div className={styles.mockupRoot}>
      <div className={styles.tabBar} role="tablist" aria-label="Phone UI screen preview">
        {SCREENS.map((tab) => (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={activeScreen === tab.id}
            className={`${styles.tabBtn} ${activeScreen === tab.id ? styles.tabBtnActive : ""}`}
            onClick={() => setActiveScreen(tab.id)}
          >
            {tab.label}
          </button>
        ))}
      </div>

      <div
        className={styles.stage}
        onMouseMove={handleMouseMove}
        onMouseLeave={resetTilt}
      >
        <div className={styles.ambientGlow} aria-hidden="true" />

        <div
          className={styles.phoneFrame}
          style={{
            transform: `rotateX(${tilt.rx}deg) rotateY(${tilt.ry}deg)`,
          }}
        >
          <div
            className={`${styles.phoneScreen} ${
              theme === "dark" ? styles.screenDark : styles.screenLight
            }`}
          >
            {/* Status Bar */}
            <div className={styles.statusBar}>
              <span>9:41</span>
              <span className={styles.cameraPunch} aria-hidden="true" />
              <span className={styles.statusIcons}>
                <span>5G</span>
                <span>100%</span>
              </span>
            </div>

            {/* Active Screen Content */}
            <div className={styles.screenBody}>
              <div className={styles.appHeader}>
                <div className={styles.appTitleWrap}>
                  <GlimpseLogo size={20} />
                  <span className={styles.appTitle}>Glimpse</span>
                </div>
                <span className={styles.vaultChip}>On-Device AI</span>
              </div>

              {activeScreen === "home" && (
                <>
                  <div className={styles.searchBar}>
                    <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden="true">
                      <circle cx="11" cy="11" r="7" />
                      <path d="m20 20-3.5-3.5" />
                    </svg>
                    <span>Search OCR, UPI, places, faces…</span>
                  </div>

                  <div className={styles.miniBento}>
                    <div className={styles.miniCard}>
                      <span className={styles.pastelDot} style={{ background: "rgba(110, 231, 183, 0.24)", color: "#34d399" }}>
                        <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2">
                          <path d="M4 3h16v18l-3-2-3 2-2-2-2 2-3-2-3 2V3Z" />
                        </svg>
                      </span>
                      <span className={styles.miniCardTitle}>Receipts &amp; UPI</span>
                      <span className={styles.miniCardSub}>142 offline OCR</span>
                    </div>

                    <div className={styles.miniCard}>
                      <span className={styles.pastelDot} style={{ background: "rgba(165, 180, 252, 0.24)", color: "#818cf8" }}>
                        <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2">
                          <circle cx="12" cy="8" r="4" />
                          <path d="M4 20c1.5-4 14.5-4 16 0" />
                        </svg>
                      </span>
                      <span className={styles.miniCardTitle}>People</span>
                      <span className={styles.miniCardSub}>18 face clusters</span>
                    </div>

                    <div className={styles.miniCard}>
                      <span className={styles.pastelDot} style={{ background: "rgba(125, 211, 252, 0.24)", color: "#38bdf8" }}>
                        <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2">
                          <path d="M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21Z" />
                          <circle cx="12" cy="9.5" r="2.2" />
                        </svg>
                      </span>
                      <span className={styles.miniCardTitle}>Places</span>
                      <span className={styles.miniCardSub}>24 EXIF cities</span>
                    </div>

                    <div className={styles.miniCard}>
                      <span className={styles.pastelDot} style={{ background: "rgba(252, 211, 77, 0.24)", color: "#f59e0b" }}>
                        <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2">
                          <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8Z" />
                          <path d="M14 2v6h6" />
                        </svg>
                      </span>
                      <span className={styles.miniCardTitle}>Documents</span>
                      <span className={styles.miniCardSub}>63 scanned</span>
                    </div>
                  </div>

                  <div className={styles.photoStrip}>
                    <div
                      className={styles.photoTile}
                      style={{ background: "linear-gradient(155deg, #3b82f6, #1e1b4b)" }}
                    >
                      <span className={styles.tileLabel}>Manali 4K</span>
                    </div>
                    <div
                      className={styles.photoTile}
                      style={{ background: "linear-gradient(155deg, #ec4899, #4c1d95)" }}
                    >
                      <span className={styles.tileLabel}>Concert ♥</span>
                    </div>
                    <div
                      className={styles.photoTile}
                      style={{ background: "linear-gradient(155deg, #10b981, #064e3b)" }}
                    >
                      <span className={styles.tileLabel}>B2 Vault</span>
                    </div>
                  </div>
                </>
              )}

              {activeScreen === "people" && (
                <>
                  <div className={styles.searchBar}>
                    <span>ML Kit Face Clustering • 100% Local</span>
                  </div>

                  <div className={styles.clusterGrid}>
                    {[
                      { initials: "A", name: "Ananya", count: "312 photos", bg: "#A7C7FF" },
                      { initials: "R", name: "Rohan", count: "184 photos", bg: "#F9A8D4" },
                      { initials: "F", name: "Family", count: "96 photos", bg: "#6EE7B7" },
                      { initials: "T", name: "Trip Squad", count: "64 photos", bg: "#FCD34D" },
                    ].map((person) => (
                      <div key={person.name} className={styles.clusterCard}>
                        <span className={styles.avatarRing} style={{ background: person.bg }}>
                          {person.initials}
                        </span>
                        <div>
                          <div className={styles.miniCardTitle}>{person.name}</div>
                          <div className={styles.miniCardSub}>{person.count}</div>
                        </div>
                      </div>
                    ))}
                  </div>

                  <div className={styles.placesStrip}>
                    <span className={styles.miniCardTitle}>Offline EXIF GPS Places</span>
                    <div className={styles.chipRow}>
                      {["Udaipur (118)", "Bengaluru (92)", "Ladakh (54)", "Goa (41)"].map(
                        (place) => (
                          <span key={place} className={styles.placeChip}>
                            {place}
                          </span>
                        )
                      )}
                    </div>
                  </div>
                </>
              )}

              {activeScreen === "watch" && (
                <>
                  <div className={styles.folderChips}>
                    {["All", "Camera", "WhatsApp Video"].map((folder) => (
                      <button
                        key={folder}
                        type="button"
                        className={`${styles.folderChip} ${
                          activeFolder === folder ? styles.folderChipActive : ""
                        }`}
                        onClick={() => setActiveFolder(folder)}
                      >
                        {folder}
                      </button>
                    ))}
                  </div>

                  <div className={styles.watchPlayer}>
                    <div className={styles.watchTop}>
                      <span>{activeFolder} • 4K 60fps</span>
                      <span>01:24 / 02:10</span>
                    </div>
                    <div className={styles.watchCenter}>
                      <button
                        type="button"
                        className={styles.playCircle}
                        onClick={() => setVideoPlaying((p) => !p)}
                        aria-label={videoPlaying ? "Pause preview video" : "Play preview video"}
                      >
                        {videoPlaying ? "❚❚" : "▶"}
                      </button>
                    </div>
                    <div className={styles.progressTrack}>
                      <div
                        className={styles.progressFill}
                        style={{ width: videoPlaying ? "64%" : "42%" }}
                      />
                    </div>
                  </div>

                  <button
                    type="button"
                    className={styles.miniPlayerToggle}
                    onClick={() => setMiniWindowOpen((prev) => !prev)}
                  >
                    {miniWindowOpen
                      ? "Floating Mini-Window: Active"
                      : "Enable Floating Mini-Window"}
                  </button>

                  {miniWindowOpen && (
                    <div className={styles.floatingMiniWindow}>
                      <div className={styles.watchTop}>
                        <span>Mini-Player</span>
                        <button
                          type="button"
                          onClick={() => setMiniWindowOpen(false)}
                          aria-label="Close floating mini-window"
                          style={{ color: "#fff", fontWeight: 700 }}
                        >
                          ✕
                        </button>
                      </div>
                      <div style={{ fontSize: "0.65rem", opacity: 0.85 }}>
                        Drag anywhere while browsing
                      </div>
                    </div>
                  )}
                </>
              )}
            </div>

            {/* Liquid Glass Bottom Pill */}
            <div className={styles.phoneBottomNav}>
              {SCREENS.map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  className={`${styles.phoneNavItem} ${
                    activeScreen === tab.id ? styles.phoneNavItemActive : ""
                  }`}
                  onClick={() => setActiveScreen(tab.id)}
                >
                  {tab.id === "home" ? "Home" : tab.id === "people" ? "People" : "Watch"}
                </button>
              ))}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
