"use client";

import type { ReactNode } from "react";
import styles from "./OrbitalHeroRing.module.css";

interface OrbitalHeroRingProps {
  children: ReactNode;
}

const ORBIT_BADGES = [
  { angle: 0, label: "OCR", glyph: "✦" },
  { angle: 72, label: "Faces", glyph: "◎" },
  { angle: 144, label: "Video", glyph: "▷" },
  { angle: 216, label: "Notes", glyph: "♪" },
  { angle: 288, label: "Fonts", glyph: "Aa" },
] as const;

export function OrbitalHeroRing({ children }: OrbitalHeroRingProps) {
  return (
    <div className={styles.orbitWrap}>
      <div className={styles.ring} aria-hidden="true">
        {ORBIT_BADGES.map((badge) => (
          <div
            key={badge.label}
            className={styles.node}
            style={{
              transform: `rotate(${badge.angle}deg) translate(72px) rotate(-${badge.angle}deg)`,
            }}
            title={badge.label}
          >
            <span className={styles.nodeInner}>{badge.glyph}</span>
          </div>
        ))}
      </div>
      <div className={styles.centerSlot}>{children}</div>
    </div>
  );
}
