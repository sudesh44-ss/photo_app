"use client";

import { useRef, useState } from "react";

export interface CarouselImage {
  src: string;
  alt: string;
}

export function ReleaseImageCarousel({ images }: { images: CarouselImage[] }) {
  const trackRef = useRef<HTMLDivElement | null>(null);
  const [activeIdx, setActiveIdx] = useState(0);

  if (images.length === 0) return null;

  const handleScroll = () => {
    const el = trackRef.current;
    if (!el || el.clientWidth <= 0) return;
    const idx = Math.round(el.scrollLeft / el.clientWidth);
    setActiveIdx(Math.max(0, Math.min(images.length - 1, idx)));
  };

  const scrollToSlide = (idx: number) => {
    const el = trackRef.current;
    if (!el) return;
    el.scrollTo({ left: idx * el.clientWidth, behavior: "smooth" });
    setActiveIdx(idx);
  };

  return (
    <div style={{ margin: "16px 0 18px" }}>
      <div
        ref={trackRef}
        onScroll={handleScroll}
        style={{
          display: "flex",
          overflowX: "auto",
          scrollSnapType: "x mandatory",
          scrollBehavior: "smooth",
          scrollbarWidth: "none",
          borderRadius: "16px",
          border: "1px solid var(--hairline)",
          background: "var(--code-bg)",
        }}
      >
        {images.map((img, idx) => (
          <div
            key={`${img.src}-${idx}`}
            style={{
              width: "100%",
              flexShrink: 0,
              scrollSnapAlign: "center",
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              padding: "8px",
            }}
          >
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img
              src={img.src}
              alt={img.alt || `Release preview ${idx + 1}`}
              style={{
                width: "100%",
                maxHeight: "420px",
                objectFit: "contain",
                borderRadius: "12px",
                display: "block",
              }}
            />
          </div>
        ))}
      </div>

      {images.length >= 2 && (
        <div
          role="tablist"
          aria-label="Release images"
          style={{
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            gap: "6px",
            marginTop: "10px",
          }}
        >
          {images.map((_, idx) => {
            const active = idx === activeIdx;
            return (
              <button
                key={idx}
                type="button"
                role="tab"
                aria-selected={active}
                aria-label={`View image ${idx + 1}`}
                onClick={() => scrollToSlide(idx)}
                style={{
                  border: 0,
                  padding: 0,
                  width: active ? "8px" : "6px",
                  height: active ? "8px" : "6px",
                  borderRadius: "999px",
                  background: active ? "var(--text-primary)" : "var(--hairline-strong)",
                  cursor: "pointer",
                  transition: "width 0.2s ease, height 0.2s ease, background-color 0.2s ease",
                }}
              />
            );
          })}
        </div>
      )}
    </div>
  );
}
