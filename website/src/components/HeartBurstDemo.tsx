"use client";

import { useEffect, useRef, useState, type CSSProperties } from "react";
import styles from "./HeartBurstDemo.module.css";

interface ParticleVector {
  tx: string;
  ty: string;
  glyph: string;
}

const PARTICLES: readonly ParticleVector[] = [
  { tx: "-58px", ty: "-62px", glyph: "♥" },
  { tx: "0px", ty: "-76px", glyph: "✦" },
  { tx: "58px", ty: "-58px", glyph: "♥" },
  { tx: "74px", ty: "-8px", glyph: "✦" },
  { tx: "56px", ty: "54px", glyph: "♥" },
  { tx: "-4px", ty: "70px", glyph: "✦" },
  { tx: "-56px", ty: "52px", glyph: "♥" },
  { tx: "-74px", ty: "-10px", glyph: "✦" },
];

const STAGES = [
  "01 Kinetic Pop",
  "02 Shockwave Ring",
  "03 Particle Burst",
  "04 Pink Edge Glow",
] as const;

export function HeartBurstDemo() {
  const [burstKey, setBurstKey] = useState(0);
  const [likeCount, setLikeCount] = useState(128);
  const [activeStage, setActiveStage] = useState<number>(0);
  const [pinkEdgeActive, setPinkEdgeActive] = useState(false);
  const timersRef = useRef<number[]>([]);

  const clearTimers = () => {
    for (const id of timersRef.current) window.clearTimeout(id);
    timersRef.current = [];
  };

  useEffect(() => clearTimers, []);

  const triggerBurst = () => {
    clearTimers();
    setBurstKey((k) => k + 1);
    setLikeCount((c) => c + 1);
    setActiveStage(1);
    setPinkEdgeActive(true);

    timersRef.current.push(
      window.setTimeout(() => setActiveStage(2), 130),
      window.setTimeout(() => setActiveStage(3), 260),
      window.setTimeout(() => setActiveStage(4), 420),
      window.setTimeout(() => setPinkEdgeActive(false), 1400),
      window.setTimeout(() => setActiveStage(0), 1750)
    );
  };

  return (
    <div id="interactive-demo" className={`glassCard ${styles.demoCard}`}>
      <div
        role="button"
        tabIndex={0}
        className={`${styles.mediaStage} ${
          pinkEdgeActive ? styles.mediaStagePinkGlow : ""
        }`}
        onClick={triggerBurst}
        onKeyDown={(e) => {
          if (e.key === "Enter" || e.key === " ") {
            e.preventDefault();
            triggerBurst();
          }
        }}
        aria-label="Interactive photo card. Click or press Enter to trigger Glimpse 4-Stage Kinetic Heart Burst and Pink Edge Glow."
      >
        {/* Atmospheric Aurora Landscape Backdrop */}
        <svg
          viewBox="0 0 600 380"
          preserveAspectRatio="xMidYMid slice"
          className={styles.landscapeSvg}
          aria-hidden="true"
        >
          <defs>
            <linearGradient id="skyAurora" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0%" stopColor="#60A5FA" stopOpacity="0.45" />
              <stop offset="50%" stopColor="#818CF8" stopOpacity="0.35" />
              <stop offset="100%" stopColor="#F472B6" stopOpacity="0.3" />
            </linearGradient>
          </defs>
          <rect width="600" height="380" fill="url(#skyAurora)" />
          <circle cx="470" cy="86" r="54" fill="#A7C7FF" fillOpacity="0.24" />
          <path
            d="M0 290 L130 185 L245 255 L385 155 L520 245 L600 205 L600 380 L0 380 Z"
            fill="#0B132B"
            fillOpacity="0.72"
          />
          <path
            d="M0 325 L170 245 L310 300 L455 225 L600 295 L600 380 L0 380 Z"
            fill="#050814"
            fillOpacity="0.9"
          />
        </svg>

        <div className={styles.stageTop}>
          <span className={styles.tapPill}>Tap / Click Photo</span>
          <span className={styles.likeBadge}>♥ {likeCount}</span>
        </div>

        <div className={styles.burstAnchor} key={burstKey}>
          <span
            className={`${styles.ringOne} ${
              burstKey > 0 ? styles.ringOneActive : ""
            }`}
          />
          <span
            className={`${styles.ringTwo} ${
              burstKey > 0 ? styles.ringTwoActive : ""
            }`}
          />

          {burstKey > 0 &&
            PARTICLES.map((p, idx) => (
              <span
                key={idx}
                className={`${styles.particle} ${styles.particleBurst}`}
                style={
                  {
                    "--tx": p.tx,
                    "--ty": p.ty,
                  } as CSSProperties
                }
              >
                {p.glyph}
              </span>
            ))}

          <span
            className={`${styles.coreHeart} ${
              burstKey > 0 ? styles.coreHeartPop : styles.coreHeartIdle
            }`}
          >
            <svg
              width="52"
              height="52"
              viewBox="0 0 24 24"
              fill={burstKey > 0 ? "#F9A8D4" : "rgba(255,255,255,0.88)"}
              stroke="#FFE4F2"
              strokeWidth="1.2"
              aria-hidden="true"
            >
              <path d="M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z" />
            </svg>
          </span>
        </div>

        <div className={styles.stageBottom}>
          <span>IMG_2026_LADAKH_RAW.jpg</span>
          <span>AMOLED Edge Bloom</span>
        </div>
      </div>

      <div className={styles.infoCol}>
        <span className={styles.kicker}>✦ Live Micro-Interaction Demo</span>
        <h3 className={styles.title}>
          4-Stage Kinetic Heart Burst &amp; Light Pink Edge Glow
        </h3>
        <p className={styles.desc}>
          Every favorite in Glimpse feels physical. Double-tap or click the
          photo card to feel our signature 60fps spring-physics heart pop,
          dual shockwave rings, particle scatter, and soft pink ambient edge
          bloom.
        </p>

        <div className={styles.stagesGrid}>
          {STAGES.map((label, idx) => (
            <div
              key={label}
              className={`${styles.stageChip} ${
                activeStage >= idx + 1 ? styles.stageChipActive : ""
              }`}
            >
              {label}
            </div>
          ))}
        </div>

        <div className={styles.controlsRow}>
          <button
            type="button"
            className={styles.triggerBtn}
            onClick={triggerBurst}
          >
            <span>♥ Trigger Heart Burst</span>
          </button>
          <span className={styles.metaNote}>
            Hardware-accelerated • Zero layout shift
          </span>
        </div>
      </div>
    </div>
  );
}
