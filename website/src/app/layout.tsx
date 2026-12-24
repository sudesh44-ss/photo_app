import type { Metadata, Viewport } from "next";
import { Instrument_Serif, JetBrains_Mono, Plus_Jakarta_Sans } from "next/font/google";
import { SiteShell } from "@/components/SiteShell";
import "./globals.css";

const plusJakarta = Plus_Jakarta_Sans({
  variable: "--font-sans",
  subsets: ["latin"],
  weight: ["400", "500", "600", "700", "800"],
});

const instrumentSerif = Instrument_Serif({
  variable: "--font-serif",
  subsets: ["latin"],
  weight: ["400"],
  style: ["normal", "italic"],
});

const jetBrainsMono = JetBrains_Mono({
  variable: "--font-mono",
  subsets: ["latin"],
  weight: ["500", "600"],
});

export const viewport: Viewport = {
  width: "device-width",
  initialScale: 1,
  themeColor: "#f1eadc",
};

const OG_IMAGE_URL = "https://glimpse.sudeshcreation.shop/images/link_preview.png";

export const metadata: Metadata = {
  metadataBase: new URL("https://glimpse.sudeshcreation.shop"),
  title: "Glimpse — Private Offline Photo & Screenshot Organizer",
  description:
    "Glimpse organizes your photos, screenshots, and receipts 100% locally on Android—with zero cloud uploads. On-device OCR, face clustering, space manager, and encrypted vault.",
  openGraph: {
    title: "Glimpse — Private Offline Photo & Screenshot Organizer",
    description:
      "What if your gallery worked 100% offline? On-device OCR, face clustering, space manager, and encrypted vault for Android.",
    url: "https://glimpse.sudeshcreation.shop/",
    siteName: "Glimpse",
    type: "website",
    images: [
      {
        url: OG_IMAGE_URL,
        width: 1425,
        height: 730,
        type: "image/png",
        alt: "Glimpse — Private Offline Photo & Screenshot Organizer",
      },
    ],
  },
  twitter: {
    card: "summary_large_image",
    title: "Glimpse — Private Offline Photo & Screenshot Organizer",
    description:
      "100% On-Device AI, Zero Cloud Uploads, and warm editorial design for Android.",
    images: [OG_IMAGE_URL],
  },
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html
      lang="en"
      data-theme="light"
      data-skin="editorial"
      suppressHydrationWarning
      className={`${plusJakarta.variable} ${instrumentSerif.variable} ${jetBrainsMono.variable}`}
    >
      <head>
        <script
          dangerouslySetInnerHTML={{
            __html: `(function(){try{var t=localStorage.getItem('glimpse_theme');var s=localStorage.getItem('glimpse_skin');if(t==='dark'||t==='light')document.documentElement.setAttribute('data-theme',t);if(s==='app'||s==='editorial')document.documentElement.setAttribute('data-skin',s);}catch(e){}})();`,
          }}
        />
      </head>
      <body>
        <SiteShell>{children}</SiteShell>
      </body>
    </html>
  );
}
