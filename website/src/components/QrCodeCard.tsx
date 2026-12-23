"use client";

import { useEffect, useState } from "react";
import QRCode from "qrcode";

interface QrCodeCardProps {
  url: string;
  label: string;
}

export function QrCodeCard({ url, label }: QrCodeCardProps) {
  const [dataUrl, setDataUrl] = useState<string>("");

  useEffect(() => {
    let active = true;
    QRCode.toDataURL(url, {
      errorCorrectionLevel: "M",
      margin: 4,
      width: 320,
      color: {
        dark: "#0b1120",
        light: "#ffffff",
      },
    })
      .then((res) => {
        if (active) setDataUrl(res);
      })
      .catch(() => {
        if (active) setDataUrl("");
      });
    return () => {
      active = false;
    };
  }, [url]);

  return (
    <div
      style={{
        display: "flex",
        flexDirection: "column",
        alignItems: "center",
        gap: "10px",
        padding: "14px",
        borderRadius: "20px",
        background: "#ffffff",
        color: "#0b1120",
        boxShadow: "0 14px 30px -12px rgba(0, 0, 0, 0.45)",
      }}
    >
      {dataUrl ? (
        // eslint-disable-next-line @next/next/no-img-element
        <img
          src={dataUrl}
          alt={`QR code to download ${label}`}
          width={168}
          height={168}
          style={{
            width: "168px",
            height: "168px",
            display: "block",
            borderRadius: "10px",
            imageRendering: "pixelated",
          }}
        />
      ) : (
        <div
          style={{
            width: "168px",
            height: "168px",
            borderRadius: "10px",
            background: "#f3f4f6",
          }}
          aria-hidden="true"
        />
      )}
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
