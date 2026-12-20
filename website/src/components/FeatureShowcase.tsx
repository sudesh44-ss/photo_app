"use client";

import { BentoGrid } from "./BentoGrid";
import { HeartBurstDemo } from "./HeartBurstDemo";
import styles from "./FeatureShowcase.module.css";

export function FeatureShowcase() {
  return (
    <section id="features" className={styles.section}>
      <div className="container">
        <div className={styles.sectionHeader}>
          <span className={styles.eyebrow}>Flagship Architecture</span>
          <h2 className={styles.heading}>
            Built like a flagship. Engineered for total ownership.
          </h2>
          <p className={styles.subtitle}>
            Every interaction — from tactile heart bursts to offline SQLite OCR
            and multi-bucket cloud streaming — is crafted to feel instant and
            keep your memories strictly yours.
          </p>
        </div>

        <div className={styles.stack}>
          <HeartBurstDemo />
          <BentoGrid />
        </div>
      </div>
    </section>
  );
}
