"use client";

import type React from "react";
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

  const arrowButtonStyle = (side: "left" | "right", disabled: boolean): React.CSSProperties => ({
    position: "absolute",
    top: "50%",
    [side]: "12px",
    transform: "translateY(-50%)",
    zIndex: 2,
    width: "36px",
    height: "36px",
    borderRadius: "999px",
    border: "1px solid var(--hairline)",
    background: "var(--bg-elevated)",
    color: "var(--text-primary)",
    display: "inline-flex",
    alignItems: "center",
    justifyContent: "center",
    cursor: disabled ? "default" : "pointer",
    opacity: disabled ? 0.35 : 0.94,
    boxShadow: "0 4px 14px rgba(0, 0, 0, 0.12)",
    transition: "opacity 0.18s ease, transform 0.18s ease",
  });

  return (
    <div style={{ margin: "16px 0 18px" }}>
      <div style={{ position: "relative" }}>
        {images.length >= 2 && (
          <button
            type="button"
            aria-label="Previous image"
            disabled={activeIdx === 0}
            onClick={() => scrollToSlide(Math.max(0, activeIdx - 1))}
            style={arrowButtonStyle("left", activeIdx === 0)}
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <polyline points="15 18 9 12 15 6" />
            </svg>
          </button>
        )}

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
          <button
            type="button"
            aria-label="Next image"
            disabled={activeIdx === images.length - 1}
            onClick={() => scrollToSlide(Math.min(images.length - 1, activeIdx + 1))}
            style={arrowButtonStyle("right", activeIdx === images.length - 1)}
          >
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <polyline points="9 18 15 12 9 6" />
            </svg>
          </button>
        )}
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
