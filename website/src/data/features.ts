export type FeatureCategory =
  | "Viewing & Reels"
  | "Smart AI"
  | "Editing & Tools"
  | "Privacy & Vault"
  | "Backup & Quick Access"
  | "Customization";

export interface GlimpseFeature {
  id: string;
  title: string;
  category: FeatureCategory;
  badge: string;
  summary: string;
  whatItIs: string;
  howItWorks: readonly string[];
  howToUse: readonly string[];
  highlights: readonly string[];
  image?: string;
  imageCaption?: string;
}

export const FEATURE_CATEGORIES: readonly ("All" | FeatureCategory)[] = [
  "All",
  "Viewing & Reels",
  "Smart AI",
  "Editing & Tools",
  "Privacy & Vault",
  "Backup & Quick Access",
  "Customization",
];

export const GLIMPSE_FEATURES: readonly GlimpseFeature[] = [
  /* ───────────────────────── VIEWING & REELS ───────────────────────── */
  {
    id: "yt-mode-video-player",
    title: "YT Mode Video Player",
    category: "Viewing & Reels",
    badge: "Core",
    summary:
      "Watch your local videos and movies in a familiar, YouTube-style layout with chapters, subtitles, background audio, and Picture-in-Picture.",
    whatItIs:
      "YT Mode turns your phone's local videos into a clean, comfortable watch screen — with related videos underneath, smooth swipe controls in fullscreen, and wide format support (even tricky video types like MKV and AVI).",
    howItWorks: [
      "Open any video from your gallery to play it at the top of the screen while browsing related clips below.",
      "Tap fullscreen to unlock left/right swipe controls for brightness and volume, plus chapter markers and skip-segment prompts.",
      "Minimize to a floating Picture-in-Picture window or keep audio playing in the background while you use other apps.",
    ],
    howToUse: [
      "Binge saved lectures, tutorials, or movies from Downloads with a sleep timer and playback speed controls.",
      "Turn on dual subtitles or pause-frame text capture when studying from recorded videos.",
      "Switch to background audio mode to listen to music videos or podcasts with your screen off.",
    ],
    highlights: [
      "YouTube-style inline watch view with related videos and series episode grouping.",
      "Fullscreen-only brightness and volume gestures so normal scrolling never triggers them accidentally.",
      "Built-in software decoding fallback for tough formats, plus chapters, sleep timer, and PiP.",
    ],
  },
  {
    id: "reels-view",
    title: "Reels View",
    category: "Viewing & Reels",
    badge: "Core",
    summary:
      "Swipe vertically through your saved short clips and status videos in a smooth, full-screen Reels feed.",
    whatItIs:
      "Reels View gathers your short vertical videos into an effortless up-and-down swipe experience — completely offline and private on your phone.",
    howItWorks: [
      "Open Reels View from the media player or feed entry to jump straight into your vertical clips.",
      "Swipe up and down to move between videos with instant playback and zero algorithmic ads.",
      "Use quick on-screen actions to favorite, share, or jump to the video's folder.",
    ],
    howToUse: [
      "Rewatch saved WhatsApp statuses, travel clips, or workout videos without digging through folders.",
      "Enjoy a distraction-free, offline vertical feed while traveling on flights or low-signal areas.",
    ],
    highlights: [
      "Smooth vertical swipe navigation tailored for short local clips.",
      "100% private and offline — no algorithms, ads, or internet required.",
      "Helpful first-time walkthrough overlay so gestures feel natural immediately.",
    ],
  },
  {
    id: "heart-effects-favorites",
    title: "Heart Effects & Favorites",
    category: "Viewing & Reels",
    badge: "Fun",
    summary:
      "Double-tap photos to burst playful heart animations and collect your favorite memories in one place.",
    whatItIs:
      "A delightful visual touch for saving the photos you love most — complete with customizable heart bursts, ripple animations, and a collector dock.",
    howItWorks: [
      "Double-tap or tap the heart icon on any photo while viewing it to mark it as a favorite.",
      "Watch your chosen heart burst or neon ripple animation play right over the moment.",
      "Every hearted item appears instantly inside your Favorites smart collection.",
    ],
    howToUse: [
      "Customize animation styles from Settings to match your mood or keep things subtle.",
      "Quickly shortlist the best shots from a trip or family event just by double-tapping as you swipe.",
    ],
    highlights: [
      "Playful heart burst, collector dock, and neon ripple overlays.",
      "Instant syncing with your Favorites collection.",
      "Dedicated Heart Effects settings screen to tweak or toggle styles.",
    ],
  },
  {
    id: "memories-stories",
    title: "Memories & Stories",
    category: "Viewing & Reels",
    badge: "Core",
    summary:
      "Rediscover forgotten trips, events, and everyday moments through automatic story carousels on your Home screen.",
    whatItIs:
      "Memories & Stories gently surfaces highlights from your gallery in a clean story row, so your favorite photos don't stay buried forever.",
    howItWorks: [
      "Glimpse looks at photo dates, locations, and related moments directly on your phone.",
      "It groups meaningful highlights into bite-sized story cards right on your Home screen.",
      "Choose which memory types you want to see — or pause them anytime — inside Memories settings.",
    ],
    howToUse: [
      "Start your day with a quick look back at last year's celebration or a favorite weekend trip.",
      "Share or favorite standout photos straight from a story card.",
    ],
    highlights: [
      "Automatic story carousel created privately on your device.",
      "Customizable memory types so you only see stories you care about.",
      "Zero cloud scanning — your timeline never leaves your phone.",
    ],
  },
  {
    id: "smart-grid-collections-trash",
    title: "Smart Grid, Space Manager & Recycle Bin",
    category: "Viewing & Reels",
    badge: "v5.0",
    summary:
      "Pinch-to-zoom between 1 and 6 columns, group items by Day/Week/Month/Year, clean up duplicates safely, and recover deleted files from the Recycle Bin.",
    whatItIs:
      "Everything you expect from a modern photo gallery — fluid zooming, clear date grouping, smart cleanup tools, and a safety-net Recycle Bin for photos and videos.",
    howItWorks: [
      "Use two fingers to pinch in or out on your photo and cleanup grids to adjust how many items fit per row.",
      "Switch between Day, Week, Month, and Year groupings to scan large folders effortlessly.",
      "When you clean up duplicates, large videos, or old screenshots in Space Manager, items move safely to the Recycle Bin first.",
    ],
    howToUse: [
      "Zoom out to find a photo from months ago in seconds, then zoom in to inspect details.",
      "Free gigabytes of storage by clearing old WhatsApp media, similar shots, and duplicate downloads.",
      "Restore accidentally deleted photos or videos from the Recycle Bin before permanent removal.",
    ],
    highlights: [
      "2-finger pinch-to-zoom (1–6 columns) with smooth date grouping.",
      "Smart cleanup categories for duplicates, similar photos, large videos, and old screenshots.",
      "Safe delete flow backed by a built-in Recycle Bin for both photos and videos.",
    ],
  },
  {
    id: "recycle-bin-trash",
    title: "Recycle Bin (Trash & Restore)",
    category: "Viewing & Reels",
    badge: "Core",
    summary:
      "Deleted photos and videos go to a safety-net Recycle Bin first so you can easily restore accidental deletions or remove them permanently whenever you're ready.",
    whatItIs:
      "A built-in Trash folder that catches deleted photos, screenshots, and videos before they are gone for good — giving you time to double-check before permanently clearing them.",
    howItWorks: [
      "Whenever you delete a photo or video from your gallery or Space Manager, it moves safely into the Recycle Bin instead of disappearing immediately.",
      "Open Recycle Bin anytime to preview deleted items, select what you want to keep, and tap Restore to return them right back.",
      "Tap Delete Permanently (or Empty Trash) only when you're completely sure you want to free up that storage.",
    ],
    howToUse: [
      "Recover an accidentally deleted trip photo or receipt in seconds without needing third-party recovery apps.",
      "Review cleaned-up duplicates and old screenshots one last time before permanently freeing space on your phone.",
      "Keep peace of mind when tidying up large video folders.",
    ],
    highlights: [
      "Works for both photos and videos with safe soft-delete protection.",
      "One-tap Restore brings accidental deletions straight back to your gallery.",
      "Clear preview before permanently emptying storage.",
    ],
  },
  {
    id: "pip-mode",
    title: "Picture-in-Picture (PiP) Mode",
    category: "Viewing & Reels",
    badge: "v6.0",
    summary:
      "Keep watching your videos in a floating mini window while using other apps on your phone.",
    whatItIs:
      "A compact floating video player that stays on top of your screen when you press Home or switch to another app.",
    howItWorks: [
      "Automatically shrinks your playing video into a clean corner window with zero cropping (FIT mode).",
      "Matches the video's true aspect ratio so text and edges stay fully visible inside the floating frame.",
      "Lets you drag, pinch, or double-tap using Android's native window resizing to toggle smoothly between normal and expanded sizes.",
    ],
    howToUse: [
      "Reply to chats or messages without pausing the video you're watching.",
      "Browse notes, check a bill, or look up information while your tutorial keeps playing smoothly in the corner.",
    ],
    highlights: [
      "Opens cleanly in a compact corner window when pressing Home.",
      "Zero cropping inside the window — full video frame stays visible.",
      "Supports Android's native drag, pinch, and double-tap window resizing.",
    ],
  },
  {
    id: "background-play",
    title: "Background Play",
    category: "Viewing & Reels",
    badge: "v6.0",
    summary:
      "Listen to video audio smoothly even when you switch apps or lock your screen.",
    whatItIs:
      "Always-ready background audio playback with built-in media controls right in your notification panel.",
    howItWorks: [
      "As soon as a video starts playing, Glimpse adds a clean media controller to your notification shade.",
      "Audio continues without interruption when you press Home or turn off your screen.",
      "Use Play, Pause, Previous, Next, or Close straight from your notification panel or lock screen.",
    ],
    howToUse: [
      "Listen to lectures, podcasts, or music videos with the screen locked to save battery.",
      "Stay in control of playback from your notification shade while multitasking in other apps.",
    ],
    highlights: [
      "Automatic media notification appears as soon as any video starts playing.",
      "Uninterrupted audio playback when switching apps or locking your screen.",
      "Quick Play/Pause, Skip, and Close controls right in your notification shade.",
    ],
  },

  /* ───────────────────────── SMART AI ───────────────────────── */
  {
    id: "smart-search",
    title: "Smart Search",
    category: "Smart AI",
    badge: "Core",
    summary:
      "Find any bill, receipt, OTP, note, or screenshot in seconds just by typing a word that appears inside the image — completely offline.",
    whatItIs:
      "Smart Search lets you search straight inside the text of your screenshots and photos, along with your private notes, categories, and folder names — without uploading anything to the internet.",
    howItWorks: [
      "Glimpse reads text inside new screenshots and documents quietly on your phone.",
      "When you type a keyword into Search, it checks image text, filenames, folders, categories, and private notes instantly.",
      "Partial or slightly misspelled searches still surface the right results cleanly.",
    ],
    howToUse: [
      "Type 'electricity bill', 'order', or a store name to pull up an old receipt right at the counter.",
      "Find a saved Wi-Fi password, tracking code, or study slide screenshot without endless scrolling.",
      "Jump straight from a search result to the album it lives in using 'Open in Folder'.",
    ],
    highlights: [
      "Searches directly inside screenshots, bills, receipts, notes, and folders.",
      "Fast partial matching catches what you need even with slight typos.",
      "100% offline — your search queries never leave your phone.",
    ],
  },
  {
    id: "smart-copy-entities",
    title: "Smart Copy (Phone, Links, OTP & UPI)",
    category: "Smart AI",
    badge: "Popular",
    summary:
      "Tap once on any screenshot or photo to copy phone numbers, links, OTP codes, emails, or payment IDs without typing them out.",
    whatItIs:
      "Smart action pills automatically pop up above the bottom bar when Glimpse spots useful text inside a photo or screenshot.",
    howItWorks: [
      "Glimpse reads text inside your image locally on your phone (no internet needed).",
      "It recognizes phone numbers, website links, one-time passwords (OTPs), emails, and payment details like UPI or IFSC codes.",
      "Clean, tappable pills appear right below the photo so you can copy, call, or open links in a single tap.",
    ],
    howToUse: [
      "Copy a bank OTP or delivery tracking link straight from a screenshot.",
      "Call a shop or contact directly from a photo of a visiting card or poster.",
      "Grab UPI IDs and account details from payment screenshots without mistyping a single digit.",
    ],
    highlights: [
      "Instant detection for Phone Numbers, URLs, OTPs, Emails, UPI, and IFSC codes.",
      "One-tap Call, Open Link, Clean & Copy Text, and Cutout Sticker actions.",
      "Works 100% offline right inside the photo viewer.",
    ],
  },
  {
    id: "auto-categories-search",
    title: "Automatic Categories & Instant Search",
    category: "Smart AI",
    badge: "Core",
    summary:
      "Glimpse automatically sorts screenshots and photos into smart categories and lets you find anything by text, topic, or folder in milliseconds.",
    whatItIs:
      "Instead of manually dragging hundreds of screenshots into folders, Glimpse discovers useful categories on its own and makes every word inside your screenshots searchable.",
    howItWorks: [
      "As new photos and screenshots arrive, Glimpse quietly reads their text and understands their topic on your device.",
      "It groups matching items into neat auto-discovered collections like Finance, Documents, Tech, and Notes.",
      "Type any keyword in Search — even a partial or slightly misspelled word — to pull up the exact image immediately.",
    ],
    howToUse: [
      "Search 'receipt', 'wifi password', or a product name to dig up an old screenshot in seconds.",
      "Browse auto-created categories to keep bills, tickets, and study notes neatly separated.",
      "Use 'Open in Folder' from any search result to jump straight to the album where that image lives.",
    ],
    highlights: [
      "Auto-discovered topic categories without manual sorting.",
      "Fast local search across screenshot text, notes, categories, and folders.",
      "Incremental scanning processes only new or changed files to save battery.",
    ],
  },
  {
    id: "face-clustering",
    title: "On-Device Face Clustering",
    category: "Smart AI",
    badge: "Core",
    summary:
      "Automatically group photos of family and friends across Camera, WhatsApp, and Screenshots — privately on your phone.",
    whatItIs:
      "Glimpse organizes your gallery by people so you can tap someone's name or face and immediately see every photo they appear in.",
    howItWorks: [
      "Your phone detects faces locally and compares facial features without sending a single photo to any server.",
      "Matching photos are grouped into People albums that improve as you confirm or fix suggestions.",
      "The Identify & Fix screen lets you review uncertain matches, starting right from the photo you opened it on.",
    ],
    howToUse: [
      "Find every photo of a friend, child, or parent in seconds when making a birthday album.",
      "Manually tap a face on any photo if a blurry or side-angle shot was missed.",
      "Back up your named face groups so you don't have to re-tag people after switching phones.",
    ],
    highlights: [
      "100% on-device recognition — no face data leaves your phone.",
      "Identify & Fix review flow with fast neighbor loading.",
      "Manual face tagging fallback for tricky or side-profile shots.",
    ],
  },
  {
    id: "ai-prompt-studio",
    title: "AI Prompt Studio",
    category: "Smart AI",
    badge: "Optional Key",
    summary:
      "Extract and save reusable AI image prompts from inspiring artwork or reference screenshots, with your own optional API key.",
    whatItIs:
      "A handy creative tool that helps designers and creators turn visual inspiration into structured prompts and keep a searchable prompt history.",
    howItWorks: [
      "Connect your own optional API key securely on your device inside settings.",
      "Trigger prompt extraction from a photo (including quick triple-tap dispatch).",
      "Extracted prompts are saved to your local prompt history so you can copy, tweak, and reuse them anytime.",
    ],
    howToUse: [
      "Save lighting, mood, and composition ideas from reference images for your next creative project.",
      "Keep all your favorite prompts organized alongside the inspiration images they came from.",
    ],
    highlights: [
      "Uses your own optional API key stored securely on-device.",
      "Quick triple-tap trigger for effortless prompt capture.",
      "Built-in prompt history for easy copying and reuse.",
    ],
  },
  {
    id: "ai-watermark-remover",
    title: "AI Watermark Remover",
    category: "Smart AI",
    badge: "New",
    summary:
      "Detect and cleanly remove distracting watermarks, timestamps, or logos from photos and videos right on your device.",
    whatItIs:
      "A built-in cleanup tool for both single images, batches of photos, and videos — designed to run locally without uploading your media to random websites.",
    howItWorks: [
      "Open the Watermark Remover tool on any photo or video to automatically detect or manually mark unwanted overlays.",
      "Preview the cleaned result on-device before saving a fresh copy.",
      "Use Batch Watermark Studio when you need to clean several similar photos in one go.",
    ],
    howToUse: [
      "Clean distracting corner timestamps or logos off saved wallpapers and graphics.",
      "Remove unwanted overlay badges from your own video clips before re-sharing.",
    ],
    highlights: [
      "Works for single photos, batch images, and video clips.",
      "Runs locally on your phone — no sketchy third-party upload sites.",
      "Always saves cleanly without risking your original file.",
    ],
  },
  {
    id: "sticker-copy-cutout",
    title: "Sticker Copy & Subject Cutout",
    category: "Smart AI",
    badge: "Core",
    summary:
      "Lift the main person or subject out of a photo with one tap and copy or share it like a clean sticker.",
    whatItIs:
      "Subject Cutout separates the foreground subject from the background right inside the photo viewer, turning everyday pictures into ready-to-use stickers.",
    howItWorks: [
      "When viewing a photo with a clear subject, tap the Cutout Sticker action.",
      "Glimpse cleanly isolates the subject on your phone with transparent edges.",
      "Copy the sticker straight to your clipboard or share it into chat apps and collages.",
    ],
    howToUse: [
      "Make instant reaction stickers from funny photos of friends or pets.",
      "Paste clean cutouts into notes, thumbnails, presentations, or photo collages.",
    ],
    highlights: [
      "One-tap subject isolation processed right on your device.",
      "Transparent cutout ready for stickers, chats, or collages.",
      "Fast and private — no cloud background-removal servers.",
    ],
  },

  /* ───────────────────────── EDITING & TOOLS ───────────────────────── */
  {
    id: "image-to-pdf",
    title: "Image to PDF & Document Scanner",
    category: "Editing & Tools",
    badge: "Core",
    summary:
      "Scan paper receipts, IDs, or notes and export single or multiple images straight into clean PDF files.",
    whatItIs:
      "A built-in document scanner and PDF exporter so you don't need a separate bloated scanner app cluttering your phone.",
    howItWorks: [
      "Open any document photo or launch the Document Scanner modal directly from the viewer.",
      "Adjust framing and cleanliness so text stays sharp and easy to read.",
      "Pick your save folder with the PDF Export sheet and share or store the finished document instantly.",
    ],
    howToUse: [
      "Combine multiple bill screenshots or exam notes into a single tidy PDF.",
      "Scan receipts, forms, and warranty cards and save them straight to a safe folder.",
    ],
    highlights: [
      "Clean document scanning sheet right inside the gallery.",
      "Choose your exact export location before saving PDFs.",
      "Ideal for receipts, bills, ID copies, and study handouts.",
    ],
  },
  {
    id: "photo-editor",
    title: "Photo Editor",
    category: "Editing & Tools",
    badge: "Core",
    summary:
      "Crop, straighten, blur backgrounds, erase distractions, doodle, blur sensitive spots, and enhance lighting right inside Glimpse.",
    whatItIs:
      "A full-featured everyday photo editor built into your gallery — from quick fixes like horizon straightening to creative tools like Magic Eraser and Bokeh Blur.",
    howItWorks: [
      "Tap Edit on any photo to adjust lighting, filters, framing, perspective, or beauty retouching.",
      "Use Magic Eraser to brush away small distractions or Mosaic to blur private info before sharing.",
      "Save a fresh edited copy so your original photo stays untouched.",
    ],
    howToUse: [
      "Blur out phone numbers, addresses, or faces in a screenshot before posting it online.",
      "Quickly sharpen slightly blurry shots, straighten tilted horizons, or draw quick highlights.",
      "Compress oversized photos losslessly to save storage without ruining quality.",
    ],
    highlights: [
      "Magic Eraser, Bokeh Blur, Unblur/Upscale, Beauty, and Light Effects.",
      "Horizon/perspective straightening, Doodle markup, and Mosaic privacy blur.",
      "Non-destructive saves keep your original shot safe.",
    ],
  },
  {
    id: "video-editor-maker",
    title: "Video Editor, Maker & Collage Studio",
    category: "Editing & Tools",
    badge: "Core",
    summary:
      "Trim and edit clips, shrink large videos to a target file size, stitch photo/video creations, and build collages.",
    whatItIs:
      "A lightweight creative suite inside Glimpse for turning raw clips and photos into polished videos and share-ready collages.",
    howItWorks: [
      "Open the Video Editor to trim, adjust, and export clips with thermal-safe background processing.",
      "Use the Video Compressor when you need a huge video to fit under a chat app's size limit.",
      "Pick photos and clips in Video Maker Studio or Collage Studio to assemble quick stories and grids.",
    ],
    howToUse: [
      "Shrink a 200 MB screen recording down to a shareable size for WhatsApp or email.",
      "Stitch trip highlights into a short video montage without switching apps.",
      "Create side-by-side before/after comparisons or clean multi-photo collages.",
    ],
    highlights: [
      "Built-in Video Editor and thermal-safe export queue.",
      "Target-size Video Compressor for easy messaging and uploads.",
      "Video Maker Studio and Collage Studio for quick creations.",
    ],
  },
  {
    id: "metadata-exif-remover",
    title: "Metadata & EXIF Remover",
    category: "Editing & Tools",
    badge: "Privacy",
    summary:
      "View hidden camera and location tags inside your photos and strip sensitive metadata before you share them.",
    whatItIs:
      "Photos quietly carry extra details like GPS coordinates, camera model, and timestamps. Glimpse lets you inspect, edit, or wipe that info cleanly.",
    howItWorks: [
      "Open the Metadata Editor from any photo's info or viewer sheet to see what details are attached.",
      "Remove location and hidden tags individually, across a batch of images, or automatically while sharing.",
    ],
    howToUse: [
      "Strip your home GPS location before posting a photo on social media or forums.",
      "Fix incorrect capture dates or clean metadata across multiple photos at once.",
    ],
    highlights: [
      "Built-in EXIF viewer and editor for single photos and batches.",
      "Automatic metadata sanitizer option when sharing images.",
      "Protects your exact GPS location and device fingerprint.",
    ],
  },

  /* ───────────────────────── PRIVACY & VAULT ───────────────────────── */
  {
    id: "on-device-privacy",
    title: "100% On-Device Privacy",
    category: "Privacy & Vault",
    badge: "Core",
    summary:
      "Your photos, text scans, and face groups stay on your phone — with zero ad tracking, zero forced cloud, and Recents screen protection.",
    whatItIs:
      "Glimpse is designed from the ground up as a local-first gallery. Core smart features run directly on your device instead of uploading your life to someone else's server.",
    howItWorks: [
      "Reading text in screenshots, recognizing faces, and grouping smart categories all happen locally on your phone.",
      "App backup flags are locked down so private gallery data isn't unexpectedly copied off your device.",
      "Recents Stealth hides your gallery preview when you switch between apps.",
    ],
    howToUse: [
      "Store personal screenshots, receipts, and family photos with complete peace of mind.",
      "Keep your gallery private in public spaces by hiding previews from the Android Recents switcher.",
    ],
    highlights: [
      "Zero forced cloud uploads for OCR, face clustering, or smart sorting.",
      "System auto-backup disabled (`allowBackup=\"false\"`) to protect private app data.",
      "Optional Recents stealth mode blurs or hides thumbnails when multitasking.",
    ],
  },
  {
    id: "security-vault-hidden",
    title: "Security Vault, Decoy Vault & Hidden Media",
    category: "Privacy & Vault",
    badge: "Core",
    summary:
      "Lock sensitive documents, hidden photos, videos, and folders behind 6 unlock methods — including Fingerprint, Face Scan, PIN, Pattern, and Password.",
    whatItIs:
      "A private, protected space inside Glimpse for your most sensitive files — complete with separate Hidden Photos, Videos, and Folders plus an optional Decoy Vault.",
    howItWorks: [
      "Move personal photos, videos, or entire folders into Hidden Media so they disappear from your regular timeline and search.",
      "Protect the Vault with your choice of Screen Lock, 3×3 Pattern, 4/6-digit PIN, Strong Password, Fingerprint, or Face Scan.",
      "Set up a Decoy Vault for an extra layer of discretion when you need it.",
    ],
    howToUse: [
      "Lock ID cards, bank documents, medical reports, and private albums securely.",
      "Use Sensitive Document Shield to catch and protect files that look like IDs or private paperwork.",
      "Unlock swiftly with your fingerprint while keeping strong fallback protection.",
    ],
    highlights: [
      "6 unlock methods: System Lock, Pattern, PIN, Password, Fingerprint, and Face Scan.",
      "Dedicated Hidden Photos, Hidden Videos, Hidden Folders, and Decoy Vault.",
      "Sensitive Document Shield helps keep private IDs and paperwork protected.",
    ],
  },
  {
    id: "single-image-lock",
    title: "Single Image Lock (Safe-View Lock)",
    category: "Privacy & Vault",
    badge: "Privacy",
    summary:
      "Hand your phone to someone to show one photo — and lock the viewer so they can't accidentally swipe left or right into anything else.",
    whatItIs:
      "Safe-View Lock freezes your screen on a single chosen image inside the viewer, keeping the rest of your gallery completely off-limits.",
    howToUse: [
      "Open the photo you want to share in person, tap the More (3-dot) menu, and choose Safe-View Lock.",
      "Pass your phone over freely — swiping to other photos stays blocked until you unlock it yourself.",
    ],
    howItWorks: [
      "When activated, Safe-View Lock temporarily disables gallery swiping and navigation gestures on that photo.",
      "Unlocking restores normal browsing right where you left off.",
    ],
    highlights: [
      "No more awkward 'don't swipe!' moments when handing your phone to friends.",
      "Accessible straight from the photo viewer's 3-dot More menu.",
      "Works smoothly alongside your Vault and device authentication.",
    ],
  },
  {
    id: "suspicious-mode",
    title: "2-Tier Security & Suspicious Mode",
    category: "Privacy & Vault",
    badge: "v5.0",
    summary:
      "Catch disguised or suspicious files hiding in your media folders with an always-on check plus an optional deep scanner.",
    whatItIs:
      "A quiet file-safety guard that inspects the real type of files inside your gallery folders and alerts you if something looks disguised or unusual.",
    howItWorks: [
      "Baseline protection runs gently in the background to check file headers for apps, archives, or PDFs disguised with photo/video extensions.",
      "Turn on Suspicious Mode in Privacy & Security for deeper checks: extra hidden data tucked behind images, double extensions, and unusually large hidden files.",
      "If anything looks fishy, a clear alert shows the exact file path so you can inspect it, trust/ignore it, or send it to the Recycle Bin.",
    ],
    howToUse: [
      "Keep suspicious downloads from disguising themselves as ordinary WhatsApp images or wallpapers.",
      "Review flagged files calmly with one-tap View Location, Ignore, or Move to Recycle Bin options.",
    ],
    highlights: [
      "Always-on baseline check for disguised apps, archives, and documents.",
      "Opt-in Suspicious Mode adds deeper checks for hidden trailing data and double extensions.",
      "Clear high-priority alerts with exact file paths and safe actions.",
    ],
  },
  {
    id: "voice-memos-notes",
    title: "Encrypted Private Notes & Voice Memos",
    category: "Privacy & Vault",
    badge: "Core",
    summary:
      "Attach private text notes and playable waveform voice memos directly to any photo or screenshot.",
    whatItIs:
      "Sometimes a photo needs context that you don't want to forget. Glimpse lets you attach encrypted notes and voice recordings directly to the image itself.",
    howItWorks: [
      "Open a photo's info/detail sheet to type a private note or record a quick voice memo.",
      "Play recordings back with an interactive waveform player and adjustable speed.",
      "Every annotated photo appears automatically in your dedicated Saved Notes Smart Collection.",
    ],
    howToUse: [
      "Record a quick voice reminder on a photo of a car part, prescription, or whiteboard.",
      "Write down warranty details, gift ideas, or context behind an old screenshot.",
    ],
    highlights: [
      "Encrypted private notes attached straight to photos and screenshots.",
      "Polished waveform audio player with playback speed controls.",
      "Dedicated Saved Notes Smart Collection gathers all annotated items live.",
    ],
  },

  /* ───────────────────────── BACKUP & QUICK ACCESS ───────────────────────── */
  {
    id: "cloud-b2-google-photos",
    title: "Backblaze B2 & Google Photos Connect",
    category: "Backup & Quick Access",
    badge: "Cloud",
    summary:
      "Optional cloud connectivity: back up privately to your own Backblaze B2 vault or connect Google Photos and Google Takeout archives.",
    whatItIs:
      "Glimpse stays 100% local by default, but whenever you want extra off-device safety, you can connect your own Backblaze B2 bucket or import/stream from Google Photos.",
    howItWorks: [
      "Backblaze B2 Vault lets you upload encrypted backups using your own bucket and stream thumbnails on demand without cluttering your phone's storage.",
      "Google Photos Bridge and Google Takeout Importer let you bring in cloud albums and archives smoothly.",
      "Everything is strictly opt-in — if you never connect an account, nothing ever leaves your device.",
    ],
    howToUse: [
      "Keep an affordable, private off-site copy of your most important photos in Backblaze B2.",
      "Import your old Google Takeout photo archives into Glimpse without losing organization.",
    ],
    highlights: [
      "Optional private Backblaze B2 encrypted backup and streaming.",
      "Google Photos picker/bridge and Google Takeout archive importer.",
      "Completely opt-in — zero cloud lock-in or forced subscriptions.",
    ],
  },
  {
    id: "flexible-backup-restore",
    title: "Flexible Backup & Restore",
    category: "Backup & Quick Access",
    badge: "Core",
    summary:
      "Create portable encrypted backups of your Glimpse organization, notes, and named face groups — and restore selectively when switching phones.",
    whatItIs:
      "A flexible backup system that saves the work you've put into organizing your gallery (collections, notes, face groups, and settings) into a portable file you control.",
    howItWorks: [
      "Export a portable backup file locally whenever you want a fresh snapshot.",
      "Automatic retention cleanup keeps old backup files from piling up and wasting storage.",
      "When moving to a new phone, restore everything — or just the parts you choose.",
    ],
    howToUse: [
      "Switch phones without losing your carefully named People clusters or saved private notes.",
      "Keep a safe local backup before resetting your device or making big gallery changes.",
    ],
    highlights: [
      "Portable backup files with selective restore options.",
      "Protects face groups, annotations, collections, and preferences.",
      "Built-in retention cleanup prevents bloated backup folders.",
    ],
  },
  {
    id: "pin-sidebar-ghost-clip",
    title: "Pin Floating Bubble, Smart Sidebar & Ghost Clip",
    category: "Backup & Quick Access",
    badge: "Productivity",
    summary:
      "Pin any photo as a floating bubble over other apps, open your Smart Sidebar from any edge, or capture straight to clipboard without cluttering your gallery.",
    whatItIs:
      "Multitasking shortcuts built for real life — keep reference info visible on top of other apps and grab quick screenshots without leaving a mess behind.",
    howItWorks: [
      "Pin Floating Bubble keeps a resizable photo floating on top of other apps while you type or shop.",
      "Smart Sidebar gives you a quick slide-out dock to search and open recent screenshots from anywhere.",
      "Ghost Clipboard Capture lets you screenshot straight to your clipboard without saving extra clutter files.",
    ],
    howToUse: [
      "Pin a recipe, boarding pass, or reference chart floating above your browser or messaging app.",
      "Grab a one-time image snippet with Ghost Clip and paste it straight into a chat.",
    ],
    highlights: [
      "Resizable floating reference bubble (Pin Floating Bubble).",
      "Edge-triggered Smart Sidebar for instant screenshot access.",
      "Zero-clutter Ghost Clipboard capture via Quick Settings tile.",
    ],
  },
  {
    id: "home-screen-widget",
    title: "Home Screen Music Widget",
    category: "Backup & Quick Access",
    badge: "Widget",
    summary:
      "Control background video-in-audio playback right from your Android home screen with the sleek Nano Music widget.",
    whatItIs:
      "A compact, Glance-powered home screen widget that gives you instant play/pause, skip, and like controls for Glimpse's background playback.",
    howItWorks: [
      "Add the Nano Music Widget from your phone's widget picker.",
      "Tap controls right on your home screen to pause, skip tracks, like, or switch playback sources.",
      "Customize its look via the built-in widget preview screen inside Settings.",
    ],
    howToUse: [
      "Pause or skip background lectures and music videos without reopening the app.",
      "Match your home screen setup with compact 2×1 or 1×2 layouts.",
    ],
    highlights: [
      "Clean Play/Pause, Previous, Next, Like, and Source controls.",
      "Built-in preview screen inside Settings to see how it looks first.",
      "Designed for compact home screen layouts.",
    ],
  },
  {
    id: "extensions-plugins",
    title: "Extensions & Plugins",
    category: "Backup & Quick Access",
    badge: "Framework Ready",
    summary:
      "A built-in Extensions manager designed so optional add-ons can be installed, toggled, or removed later without bloating the core app.",
    whatItIs:
      "Inside Settings → Controls & Tools, Glimpse includes a dedicated Extensions & Plugins screen ready for future optional add-ons.",
    howItWorks: [
      "Each optional add-on lives in its own isolated folder on your device so you stay in full control.",
      "You can enable, disable, update, or remove extensions independently at any time.",
      "Note: The framework is built and ready today — the default catalog currently ships empty (`0 Active`) until optional add-ons are added.",
    ],
    howToUse: [
      "Keep the main Glimpse app lean and fast by only installing extras you actually want later.",
      "Check your active add-on count at a glance right from Main Settings.",
    ],
    highlights: [
      "Generic plugin manager and Settings UI already implemented.",
      "Isolated per-extension storage with enable/disable/remove controls.",
      "Currently ships empty (`0 Active`) — ready for future optional add-ons.",
    ],
  },

  /* ───────────────────────── CUSTOMIZATION ───────────────────────── */
  {
    id: "editorial-themes-fonts",
    title: "Dual Themes, 28 Offline Fonts & Font Size Slider",
    category: "Customization",
    badge: "v5.0",
    summary:
      "Switch between Default Liquid Glass and warm Editorial themes, pick from 28 offline-bundled fonts, and scale text size across the entire app.",
    whatItIs:
      "Deep appearance controls that let you make Glimpse look sleek and glassy, warm and editorial, or crisp pure black — all without needing internet to load fonts.",
    howItWorks: [
      "Toggle Theme Style in Settings → Appearance to switch live between Default (AMOLED / Liquid Glass) and Editorial (warm parchment & serif headings).",
      "Pick any of the 28 bundled Google Fonts — they're stored right inside the app so they load instantly offline.",
      "Drag the stepped Font Size slider (85%–130%) to see a live preview and rescale headings, labels, and body text everywhere.",
    ],
    howToUse: [
      "Switch to AMOLED Black at night for comfortable reading and extra battery savings.",
      "Choose a larger font size for effortless readability, or personalize the app with your favorite font style.",
    ],
    highlights: [
      "Default Liquid Glass, Light/Dark/AMOLED Black, and Editorial theme presets.",
      "28 unique Google Font families bundled offline right inside the app.",
      "Global Font Size slider (85%–130%) with instant live preview.",
    ],
  },
  {
    id: "offline-fonts",
    title: "28 Offline Fonts & Text Scaling",
    category: "Customization",
    badge: "v5.0",
    summary:
      "Give Glimpse a personality that matches your style with 28 built-in fonts that load instantly with zero internet, plus an easy global text size slider.",
    whatItIs:
      "A complete offline font library inside Settings → Appearance → Font Style. Pick from clean modern sans fonts, classic editorial serifs, or playful display styles — every single one stored right inside the app.",
    howItWorks: [
      "Open Font Style in Appearance settings to browse all 28 bundled font families with instant live previews.",
      "Tap any font to apply it across headings, titles, labels, and body text throughout the app.",
      "Adjust the stepped Font Size slider (85%–130%) to make everything comfortably bigger or more compact.",
    ],
    howToUse: [
      "Pick a crisp, clean font for everyday reading — or switch to a playful style whenever you want a fresh look.",
      "Increase the text size for effortless readability on bills, OCR text, and captions.",
      "Switch back to System Default anytime with a single tap.",
    ],
    highlights: [
      "All 28 font families are bundled right inside the app — zero downloads needed.",
      "Live preview shows exactly how headings and paragraphs will look.",
      "Paired with a global Font Size slider (85%–130%) that updates everywhere instantly.",
    ],
  },
  {
    id: "extensive-media-format-support",
    title: "Extensive Media Format Support",
    category: "Viewing & Reels",
    badge: "Media Engine",
    summary:
      "Browse and play a wide range of local image, video, and audio formats offline — with clear hardware/software decoding fallback and honest device-capability awareness.",
    whatItIs:
      "Glimpse combines Android platform decoders, Coil image extensions (GIF, SVG), custom image decoders (ICO, TIFF/TIF, Camera RAW preview fallback), Media3/ExoPlayer 1.5.0, and Jellyfin's FFmpeg audio decoder extension so everyday photos, animations, vector files, and videos open right on your device.",
    howItWorks: [
      "Images — Verified: JPG, JPEG, PNG (with transparency), static WebP, BMP, ICO (PNG & 24/32-bit DIB entries), and TIFF/TIF (Uncompressed, LZW, Deflate, PackBits, multi-strip, and orientation tag). Experimental (pending physical-device check): animated GIF (ImageDecoder/GifDecoder) and vector SVG (SvgDecoder). Device-dependent: HEIC/HEIF (Android 9+), AVIF (Android 12+), and native DNG. Limited (embedded-JPEG preview only, not full sensor demosaic): CR2, CR3, NEF, ARW, ORF, RW2, RAF, and PEF.",
      "Video — Core containers (Media3/ExoPlayer 1.5.0 with hardware-first decoding and software fallback): MP4, MKV, MOV, WebM, 3GP, TS/M2TS, and FLV covering H.264/AVC, H.265/HEVC, VP8, VP9, and software-decoded AV1 (Device-dependent). Legacy containers (AVI, MPEG/MPG, VOB, OGG/OGM, ASF/WMV, RM/RMVB, MXF) and legacy codecs (MPEG-1/2, MPEG-4 Part 2, DivX, Xvid, Theora, MJPEG, H.263) are Device-dependent or Unsupported depending on platform codecs.",
      "Audio — Platform + Jellyfin Media3 FFmpeg audio extension: MP3, AAC, FLAC, WAV, OGG, Opus, Vorbis, AC3, E-AC3, DTS, ALAC, and WMA (profile availability may be Device-dependent).",
    ],
    howToUse: [
      "Open photos, animated GIFs, SVGs, icons, or camera RAW files directly from your folders — EXIF orientation and transparency are preserved automatically.",
      "Play local MP4, MKV, or WebM videos with automatic hardware-first decoding; if a format or codec isn't supported on your device, Glimpse falls back safely instead of crashing.",
      "Use YT Mode's audio track selector and playback settings to switch between embedded audio streams and decoder modes when needed.",
    ],
    highlights: [
      "Images: JPG, JPEG, PNG, WebP, animated GIF, BMP, SVG, ICO, TIFF/TIF; HEIC/HEIF (Android 9+), AVIF (Android 12+); DNG & RAW embedded-JPEG previews (CR2, CR3, NEF, ARW, ORF, RW2, RAF, PEF).",
      "Video (Core): MP4, MKV, MOV, WebM, 3GP, TS/M2TS, FLV — H.264, HEVC, VP8, VP9 (HW/SW), AV1 (SW on devices without HW AV1). Legacy containers (AVI, MPEG/MPG, VOB, OGG, ASF/WMV, RM/RMVB, MXF) depend on available platform codecs.",
      "Audio: MP3, AAC, FLAC, WAV, OGG, Opus, Vorbis, AC3, E-AC3, DTS, ALAC, WMA via platform + Media3 FFmpeg audio extension.",
      "Offline-first and honest about hardware limits: no fake HDR claims on SDR displays, and graceful error handling for unsupported or corrupted files.",
    ],
  },
  {
    id: "localization",
    title: "Multi-Language Support (20 Languages)",
    category: "Customization",
    badge: "20 Locales",
    summary:
      "Use Glimpse in your preferred language with instant switching across 20 Indian and global languages.",
    whatItIs:
      "A clean, searchable language picker inside Settings → Appearance → Language that changes the app's language independently of your phone's system setting.",
    howItWorks: [
      "Browse languages cleanly under All, India, and Global tabs — or type either the English or native name in Search.",
      "Select a language and Glimpse switches immediately, remembering your choice across restarts on both new and older Android versions.",
    ],
    howToUse: [
      "Read menus and settings comfortably in Hindi, Bengali, Marathi, Telugu, Tamil, Gujarati, Spanish, French, Japanese, and more.",
      "Switch back to 'Follow device language' anytime with a single tap.",
    ],
    highlights: [
      "20 supported languages organized under All | India | Global tabs.",
      "Live search across English and native language names.",
      "Works across modern and older Android versions.",
    ],
  },
];
