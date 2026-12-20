"use client";

import { useMemo } from "react";
import { generateQrMatrix } from "@/lib/qr";

interface QrCodeCardProps {
  url: string;
  label: string;
}

export function QrCodeCard({ url, label }: QrCodeCardProps) {
  const matrix = useMemo(() => generateQrMatrix(url), [url]);
  const size = matrix.length;
  const quiet = 2;
  const viewBoxSize = size + quiet * 2;

  return (
    <div
      style={{
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        gap: "10px",
        padding: "14px",
        borderRadius: "20px",
        background: "rgba(255, 255, 255, 0.96)",
        color: "#0b1120",
        boxShadow: "0 14px 30px -12px rgba(0, 0, 0, 0.45)",
      }}
    >
      <svg
        width="136"
        height="136"
        viewBox={`0 0 ${viewBoxSize} ${viewBoxSize}`}
        shapeRendering="crispEdges"
        role="img"
        aria-label={`QR code to download ${label}`}
      >
        <rect width={viewBoxSize} height={viewBoxSize} fill="#ffffff" />
        {matrix.map((row, r) =>
          row.map((dark, c) =>
            dark ? (
              <rect
                key={`${r}-${c}`}
                x={c + quiet}
                y={r + quiet}
                width={1}
                height={1}
                fill="#0b1120"
              />
            ) : null
          )
        )}
      </svg>
      <span
        style={{
          fontSize: "0.72rem",
          fontWeight: 700,
          textAlign: "center",
          lineHeight: 1.25,
        }}
      >
        Scan on Android Phone
        <br />
        <span style={{ fontWeight: 500, color: "#4b5563" }}>{label}</span>
      </span>
    </div>
  );
}
