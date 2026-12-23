# ✨ Glimpse Website

Official showcase, download hub, and release archive for **Glimpse** — the offline-first Android AI Media Vault.

[![Live Site](https://img.shields.io/badge/Live-glimpse.sudeshcreation.shop-2e6b56?style=flat-square)](https://glimpse.sudeshcreation.shop)
[![GitHub Releases](https://img.shields.io/badge/Releases-v2.0.0-a04e2b?style=flat-square)](https://github.com/sudesh44-ss/photo_app/releases)
[![Next.js](https://img.shields.io/badge/Next.js-16.5.1_Static_Export-1c1914?style=flat-square)](https://nextjs.org/)

---

## ✨ Key Features

- **Dual Visual Skins × Light/Dark Modes:** Switch live between **Editorial** (warm parchment `#f1eadc` / dark charcoal `#0f0e0c` with `Instrument Serif`) and **App Liquid Glass** (AMOLED `#000000` / crisp `#f6f7f9` with `Plus Jakarta Sans` & blur). All 4 combinations persist via `localStorage` with zero flash on reload.
- **Interactive Request Stage & Ambient Canvas:** Subtle particle `<canvas>` (`SwarmCanvas.tsx`) and GSAP + ScrollTrigger reveals powering the interactive 3-prompt local engine preview.
- **Infinite Screenshot Marquee:** Alternating Echo-style tilted phone mockups (`ScreenshotMarquee.tsx`) displaying app previews from `public/images/`, with pause-on-hover, smooth edge fades, and `Glimpse UI` overlays.
- **Smart Download Hub:** Detects device architecture via `useDeviceDetector.ts`, highlights the recommended APK by default, collapses the remaining 4 ABIs cleanly, provides one-tap **SHA-256** copy buttons, and generates instant scannable QR codes via `qrcode`.
- **Multi-Page Static Routes:**
  - `/` — Main landing page, interactive workflow demo, screenshot marquee, core pillars, local-first diagram, download hub, and FAQ.
  - `/releases` — Master-detail release archive with search, category filters, non-wrapping APK download pills, and compact **3-pill `Added | Improved | Fixed` changelog tabs**.
  - `/connect` — Official links, email copy button, brand icons from `public/Icons/`, and **dual-click QR modals** for Instagram and Telegram.
  - `/privacy` — Local-first privacy policy (including strictly opt-in diagnostics disclosure).
  - `/terms` — Plain-English terms & conditions.

---

## 🛠️ Tech Stack

| Layer | Technology |
| --- | --- |
| **Framework** | Next.js `16.5.1` (Turbopack, Static Export `output: "export"`, `trailingSlash: true`) |
| **UI & Styling** | React `19.3.1`, CSS Modules, CSS Custom Properties (`data-skin` & `data-theme`) |
| **Language** | TypeScript `5` |
| **Motion** | GSAP `3.15.1` + `ScrollTrigger`, Canvas API (`SwarmCanvas`) |
| **QR Generation** | `qrcode` `1.5.4` (ISO-compliant quiet zone, ECC Level M) |
| **Hosting** | GitHub Pages (`glimpse.sudeshcreation.shop`) |

---

## 📁 Project Structure

```text
website/
├── next.config.ts              # Static export, trailingSlash, unoptimized images
├── package.json                # Scripts & dependencies
├── public/
│   ├── .nojekyll               # Prevents GitHub Pages from ignoring _next/
│   ├── CNAME                   # Custom domain: glimpse.sudeshcreation.shop
│   ├── Icons/                  # Brand PNG icons (Website, GitHub, Gmail, Socials)
│   ├── images/                 # App screenshots & previews for the marquee
│   └── qr/                     # Instagram & Telegram QR code images
└── src/
    ├── app/
    │   ├── layout.tsx          # Fonts, metadata & pre-paint theme/skin script
    │   ├── globals.css         # 4-combination CSS variable design system
    │   ├── page.tsx            # Landing route (/)
    │   ├── releases/page.tsx   # Release archive (/releases)
    │   ├── connect/page.tsx    # Connect & Community (/connect)
    │   ├── privacy/page.tsx    # Privacy Policy (/privacy)
    │   └── terms/page.tsx      # Terms & Conditions (/terms)
    ├── components/
    │   ├── ColonyLanding.tsx   # Editorial landing page & minimal header/drawer
    │   ├── SwarmCanvas.tsx     # Ambient floating particle canvas
    │   ├── ScreenshotMarquee.tsx # Tilted auto-scrolling phone showcase
    │   ├── DownloadHubContent.tsx # Collapsible multi-ABI hub + QR + SHA-256
    │   ├── DownloadHubModal.tsx   # Mobile-friendly download sheet modal
    │   ├── QrCodeCard.tsx      # Scannable QR generator via qrcode
    │   ├── ReleasesArchive.tsx # Searchable releases & 3-pill changelog tabs
    │   └── ConnectContent.tsx  # Social/community links & QR modals
    ├── data/
    │   ├── releases.ts         # Single source of truth for APKs, sizes & SHA-256
    │   └── releasesArchive.ts  # Past releases & categorized changelog entries
    └── hooks/
        ├── useDeviceDetector.ts # Android ABI detection & recommendation logic
        └── useTheme.tsx        # Theme (light/dark) & skin (editorial/app) provider
```

---

## 🚀 Local Development & Build

```bash
# Install dependencies
npm install

# Start local dev server
npm run dev

# Run lint checks
npm run lint

# Build static export into ./out
npm run build
```

After running `npm run build`, the static site is generated in `out/` with `out/index.html`, `out/releases/index.html`, `out/connect/index.html`, `out/privacy/index.html`, `out/terms/index.html`, `out/404.html`, `out/.nojekyll`, and `out/CNAME`.

---

## 🌐 GitHub Pages Deployment

- `next.config.ts` is configured with `output: "export"`, `trailingSlash: true`, and `images: { unoptimized: true }` (no `basePath`, since it serves from the custom domain `glimpse.sudeshcreation.shop`).
- Deploy the contents of the generated **`out/`** directory to GitHub Pages (ensuring `.nojekyll` and `CNAME` are included).
- Whenever a new Android release is built, update `src/data/releases.ts` with the exact APK filenames, sizes, and SHA-256 checksums so the Download Hub, QR codes, and `/releases` stay in sync.

---

## 🤝 Connect & Support

- **Website:** [glimpse.sudeshcreation.shop](https://glimpse.sudeshcreation.shop)
- **GitHub:** [github.com/sudesh44-ss](https://github.com/sudesh44-ss) • [Repository Releases](https://github.com/sudesh44-ss/photo_app/releases)
- **Email:** [cybersudesh@gmail.com](mailto:cybersudesh@gmail.com)
- **Instagram:** [@sudesh_surywanshi_](https://www.instagram.com/sudesh_surywanshi_)
- **YouTube:** [@sudeshsurywanshi](https://www.youtube.com/@sudeshsurywanshi) • [@sudeshcreation](https://youtube.com/@sudeshcreation)
- **LinkedIn:** [in/sudeshsurywanshi](https://www.linkedin.com/in/sudeshsurywanshi/)
- **Pinterest:** [@officialsudeshsurywanshi](https://in.pinterest.com/officialsudeshsurywanshi/)
- **Community:** Telegram (QR available on `/connect`) • Discord (*Coming soon*)

---

<p align="center">Glimpse • Made with ♥ by Sudesh</p>
