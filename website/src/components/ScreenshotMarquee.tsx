"use client";

import styles from "./ScreenshotMarquee.module.css";

interface ShowcaseItem {
  src: string;
  label: string;
  hint: string;
}

export const SCREENSHOT_SHOWCASE: readonly ShowcaseItem[] = [
  { src: "/images/screen1.png", label: "Home", hint: "Smart timeline & greetings" },
  { src: "/images/screen2.png", label: "OCR Search", hint: "Instant offline text lookup" },
  { src: "/images/screen3.png", label: "Face Clusters", hint: "Local ML Kit people groups" },
  { src: "/images/Gemini_Generated_Image_153cb09d2ccdd5de.png", label: "Collections", hint: "Organized smart albums" },
  { src: "/images/Gemini_Generated_Image_1b2e5b35cf4044e4.png", label: "Moments", hint: "Curated memory highlights" },
  { src: "/images/Gemini_Generated_Image_2b9bf6546a0fa97e.png", label: "Space Manager", hint: "Safe duplicate & size cleanup" },
  { src: "/images/Gemini_Generated_Image_323a763c26d4e90a.png", label: "Smart Vault", hint: "Encrypted & biometric-locked" },
  { src: "/images/Gemini_Generated_Image_63506f9f561fdc43.png", label: "Timeline", hint: "Browse by day, month & year" },
];

export function ScreenshotMarquee() {
  const doubled = [...SCREENSHOT_SHOWCASE, ...SCREENSHOT_SHOWCASE];

  return (
    <section className={styles.section} aria-label="App screenshots showcase">
      <div className={styles.header}>
        <span className={styles.eyebrow}>Inside Glimpse</span>
        <h2 className={styles.title}>
          Built for the way you <em>remember.</em>
        </h2>
      </div>

      <div className={styles.marqueeViewport}>
        <div className={styles.fadeLeft} aria-hidden="true" />
        <div className={styles.fadeRight} aria-hidden="true" />
        <div className={styles.track}>
          {doubled.map((item, idx) => (
            <div key={`${item.src}-${idx}`} className={styles.slide}>
              <div className={styles.phoneFrame}>
                <span className={styles.punchHole} aria-hidden="true" />
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={item.src}
                  alt={`Glimpse ${item.label} preview`}
                  className={styles.screenImg}
                  loading="lazy"
                />
                <div className={styles.overlay}>
                  <span className={styles.placeholderChip}>Glimpse UI</span>
                  <div>
                    <div className={styles.placeholderTitle}>{item.label}</div>
                    <div className={styles.placeholderSub}>{item.hint}</div>
                  </div>
                </div>
              </div>
              <span className={styles.label}>{item.label}</span>
            </div>
          ))}
        </div>
      </div>
    </section>
  );
}
