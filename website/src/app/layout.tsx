import type { Metadata, Viewport } from "next";
import { JetBrains_Mono, Plus_Jakarta_Sans } from "next/font/google";
import "./globals.css";

const plusJakarta = Plus_Jakarta_Sans({
  variable: "--font-sans",
  subsets: ["latin"],
  weight: ["400", "500", "600", "700", "800"],
});

const jetBrainsMono = JetBrains_Mono({
  variable: "--font-mono",
  subsets: ["latin"],
  weight: ["500", "600"],
});

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#000000",
};

export const metadata: Metadata = {
  title: "Glimpse — AI Media Vault | Liquid Glass Android Gallery",
  description:
    "Your Gallery, Reimagined in Liquid Glass. 100% on-device AI face clustering, offline OCR search, multi-cloud Backblaze B2 & Google Takeout vault, and AMOLED #000000 design.",
  openGraph: {
    title: "Glimpse — AI Media Vault",
    description:
      "Flagship offline-first AI Media Vault for Android. Download Multi-ABI v2.0.0 release APKs directly.",
    type: "website",
  },
  twitter: {
    card: "summary_large_image",
    title: "Glimpse — AI Media Vault",
    description:
      "100% On-Device AI, Zero Cloud Tracking, Dual-Cloud Freedom, and Frosted Liquid Glass UI.",
  },
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html
      lang="en"
      data-theme="dark"
      className={`${plusJakarta.variable} ${jetBrainsMono.variable}`}
    >
      <body>{children}</body>
    </html>
  );
}
