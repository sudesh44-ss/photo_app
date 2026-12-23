"use client";

import { useEffect, useState } from "react";
import styles from "./SectionProgressRail.module.css";

interface SectionEntry {
  id: string;
  num: string;
  label: string;
}

const SECTIONS: readonly SectionEntry[] = [
  { id: "top", num: "01", label: "Hero" },
  { id: "features", num: "02", label: "Features" },
  { id: "appearance", num: "03", label: "Customize" },
  { id: "download", num: "04", label: "Download" },
];

export function SectionProgressRail() {
  const [activeId, setActiveId] = useState("top");

  useEffect(() => {
    const elements = SECTIONS.map((s) => document.getElementById(s.id)).filter(
      (el): el is HTMLElement => el !== null
    );
    if (elements.length === 0) return;

    const observer = new IntersectionObserver(
      (entries) => {
        const visible = entries
          .filter((e) => e.isIntersecting)
          .sort((a, b) => b.intersectionRatio - a.intersectionRatio);
        if (visible[0]?.target.id) {
          setActiveId(visible[0].target.id);
        }
      },
      { rootMargin: "-25% 0px -35% 0px", threshold: [0.1, 0.35, 0.65] }
    );

    elements.forEach((el) => observer.observe(el));
    return () => observer.disconnect();
  }, []);

  return (
    <nav className={styles.rail} aria-label="Section progress">
      {SECTIONS.map((s) => {
        const isActive = s.id === activeId;
        return (
          <a
            key={s.id}
            href={`#${s.id}`}
            className={`${styles.item} ${isActive ? styles.itemActive : ""}`}
            aria-current={isActive ? "true" : undefined}
          >
            <span className={styles.label}>
              {s.num} {s.label}
            </span>
            <span className={styles.dot} aria-hidden="true" />
          </a>
        );
      })}
    </nav>
  );
}
