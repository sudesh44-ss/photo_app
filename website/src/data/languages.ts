export type LanguageTab = "all" | "india" | "global";

export interface AppLanguage {
  code: string;
  englishName: string;
  nativeName: string;
  inIndia: boolean;
  inGlobal: boolean;
  isRtl?: boolean;
}

export const SYSTEM_LANGUAGE_CODE = "system";

/**
 * Exact language catalog synced from Glimpse Android (`AppLanguageManager.kt`).
 */
export const APP_LANGUAGES: readonly AppLanguage[] = [
  { code: SYSTEM_LANGUAGE_CODE, englishName: "System Default", nativeName: "Follow browser language", inIndia: false, inGlobal: false },
  { code: "en", englishName: "English", nativeName: "English", inIndia: true, inGlobal: true },
  { code: "en-IN-hinglish", englishName: "Hinglish", nativeName: "Roman Hindi (Hinglish)", inIndia: true, inGlobal: false },
  { code: "hi", englishName: "Hindi", nativeName: "हिन्दी", inIndia: true, inGlobal: true },
  { code: "bn", englishName: "Bengali", nativeName: "বাংলা", inIndia: true, inGlobal: true },
  { code: "mr", englishName: "Marathi", nativeName: "मराठी", inIndia: true, inGlobal: false },
  { code: "te", englishName: "Telugu", nativeName: "తెలుగు", inIndia: true, inGlobal: false },
  { code: "ta", englishName: "Tamil", nativeName: "தமிழ்", inIndia: true, inGlobal: false },
  { code: "gu", englishName: "Gujarati", nativeName: "ગુજરાતી", inIndia: true, inGlobal: false },
  { code: "ur", englishName: "Urdu", nativeName: "اردو", inIndia: true, inGlobal: false, isRtl: true },
  { code: "kn", englishName: "Kannada", nativeName: "ಕನ್ನಡ", inIndia: true, inGlobal: false },
  { code: "or", englishName: "Odia", nativeName: "ଓଡ଼ିଆ", inIndia: true, inGlobal: false },
  { code: "ml", englishName: "Malayalam", nativeName: "മലയാളം", inIndia: true, inGlobal: false },
  { code: "pa", englishName: "Punjabi", nativeName: "ਪੰਜਾਬੀ", inIndia: true, inGlobal: false },
  { code: "zh-CN", englishName: "Mandarin Chinese (Simplified)", nativeName: "简体中文", inIndia: false, inGlobal: true },
  { code: "es", englishName: "Spanish", nativeName: "Español", inIndia: false, inGlobal: true },
  { code: "fr", englishName: "French", nativeName: "Français", inIndia: false, inGlobal: true },
  { code: "pt", englishName: "Portuguese", nativeName: "Português", inIndia: false, inGlobal: true },
  { code: "ru", englishName: "Russian", nativeName: "Русский", inIndia: false, inGlobal: true },
  { code: "ja", englishName: "Japanese", nativeName: "日本語", inIndia: false, inGlobal: true },
  { code: "de", englishName: "German", nativeName: "Deutsch", inIndia: false, inGlobal: true },
  { code: "ko", englishName: "Korean", nativeName: "한국어", inIndia: false, inGlobal: true },
];

export interface UiStrings {
  navHowItWorks: string;
  navFeatures: string;
  navPrivacy: string;
  navDownload: string;
  navReleases: string;
  navExtensions: string;
  navSettings: string;
  downloadApk: string;
  backToGlimpse: string;
  settingsTitle: string;
  settingsLead: string;
  languageTitle: string;
  languageSubtitle: string;
  tabAll: string;
  tabIndia: string;
  tabGlobal: string;
  searchLanguages: string;
  noLanguagesMatch: string;
  systemDefault: string;
  followBrowser: string;
  extensionsTitle: string;
  extensionsLead: string;
  extensionsStatusLabel: string;
}

const EN_STRINGS: UiStrings = {
  navHowItWorks: "How It Works",
  navFeatures: "Features",
  navPrivacy: "Privacy",
  navDownload: "Download",
  navReleases: "Releases",
  navExtensions: "Extensions",
  navSettings: "Settings",
  downloadApk: "Download APK",
  backToGlimpse: "← Back to Glimpse",
  settingsTitle: "Settings",
  settingsLead: "Customize your language and viewing preferences across the Glimpse website.",
  languageTitle: "Language",
  languageSubtitle: "Choose your preferred display language — synced with the Glimpse Android app.",
  tabAll: "All",
  tabIndia: "India",
  tabGlobal: "Global",
  searchLanguages: "Search languages...",
  noLanguagesMatch: "No languages match",
  systemDefault: "System Default",
  followBrowser: "Follow browser language",
  extensionsTitle: "Extensions & Plugins",
  extensionsLead: "Optional add-ons designed to extend Glimpse independently without bloating the core app.",
  extensionsStatusLabel: "0 Active • Framework Ready",
};

const TRANSLATIONS: Record<string, Partial<UiStrings>> = {
  hi: {
    navHowItWorks: "कैसे काम करता है",
    navFeatures: "फ़ीचर्स",
    navPrivacy: "प्राइवेसी",
    navDownload: "डाउनलोड",
    navReleases: "रिलीज़",
    navExtensions: "एक्सटेंशन",
    navSettings: "सेटिंग्स",
    downloadApk: "APK डाउनलोड करें",
    backToGlimpse: "← Glimpse पर वापस",
    settingsTitle: "सेटिंग्स",
    settingsLead: "Glimpse वेबसाइट पर अपनी भाषा और पसंद सेट करें।",
    languageTitle: "भाषा",
    languageSubtitle: "अपनी पसंदीदा भाषा चुनें — Glimpse Android ऐप के साथ सिंक।",
    tabAll: "सभी",
    tabIndia: "भारत",
    tabGlobal: "ग्लोबल",
    searchLanguages: "भाषाएँ खोजें...",
    noLanguagesMatch: "कोई भाषा नहीं मिली",
    systemDefault: "सिस्टम डिफ़ॉल्ट",
    followBrowser: "ब्राउज़र भाषा का पालन करें",
    extensionsTitle: "एक्सटेंशन और प्लगइन",
    extensionsLead: "मुख्य ऐप को भारी किए बिना Glimpse को बढ़ाने वाले वैकल्पिक ऐड-ऑन।",
  },
  "en-IN-hinglish": {
    navHowItWorks: "Kaise Kaam Karta Hai",
    navFeatures: "Features",
    navPrivacy: "Privacy",
    navDownload: "Download",
    navReleases: "Releases",
    navExtensions: "Extensions",
    navSettings: "Settings",
    settingsTitle: "Settings",
    settingsLead: "Glimpse website par apni preferred language select karein.",
    languageTitle: "Language (Bhasha)",
    tabAll: "All",
    tabIndia: "India",
    tabGlobal: "Global",
    searchLanguages: "Bhasha search karein...",
    systemDefault: "System Default",
    followBrowser: "Browser ki language follow karein",
  },
  bn: {
    navFeatures: "ফিচারসমূহ",
    navPrivacy: "গোপনীয়তা",
    navDownload: "ডাউনলোড",
    navReleases: "রিলিজ",
    navExtensions: "এক্সটেনশন",
    navSettings: "সেটিংস",
    settingsTitle: "সেটিংস",
    languageTitle: "ভাষা",
    tabAll: "সব",
    tabIndia: "ভারত",
    tabGlobal: "গ্লোবাল",
    searchLanguages: "ভাষা খুঁজুন...",
    systemDefault: "সিস্টেম ডিফল্ট",
    followBrowser: "ব্রাউজারের ভাষা অনুসরণ করুন",
  },
  es: {
    navHowItWorks: "Cómo funciona",
    navFeatures: "Funciones",
    navPrivacy: "Privacidad",
    navDownload: "Descargar",
    navReleases: "Versiones",
    navExtensions: "Extensiones",
    navSettings: "Ajustes",
    settingsTitle: "Ajustes",
    languageTitle: "Idioma",
    tabAll: "Todos",
    tabIndia: "India",
    tabGlobal: "Global",
    searchLanguages: "Buscar idiomas...",
    systemDefault: "Predeterminado del sistema",
    followBrowser: "Usar idioma del navegador",
  },
  fr: {
    navHowItWorks: "Comment ça marche",
    navFeatures: "Fonctionnalités",
    navPrivacy: "Confidentialité",
    navDownload: "Télécharger",
    navReleases: "Versions",
    navExtensions: "Extensions",
    navSettings: "Paramètres",
    settingsTitle: "Paramètres",
    languageTitle: "Langue",
    tabAll: "Tout",
    tabIndia: "Inde",
    tabGlobal: "Global",
    searchLanguages: "Rechercher une langue...",
    systemDefault: "Par défaut du système",
    followBrowser: "Suivre la langue du navigateur",
  },
  de: {
    navFeatures: "Funktionen",
    navPrivacy: "Datenschutz",
    navDownload: "Download",
    navReleases: "Versionen",
    navExtensions: "Erweiterungen",
    navSettings: "Einstellungen",
    settingsTitle: "Einstellungen",
    languageTitle: "Sprache",
    tabAll: "Alle",
    tabIndia: "Indien",
    tabGlobal: "Global",
    searchLanguages: "Sprachen suchen...",
  },
  ja: {
    navFeatures: "機能",
    navPrivacy: "プライバシー",
    navDownload: "ダウンロード",
    navReleases: "リリース",
    navExtensions: "拡張機能",
    navSettings: "設定",
    settingsTitle: "設定",
    languageTitle: "言語",
    tabAll: "すべて",
    tabIndia: "インド",
    tabGlobal: "グローバル",
    searchLanguages: "言語を検索...",
  },
  ko: {
    navFeatures: "기능",
    navPrivacy: "개인정보",
    navDownload: "다운로드",
    navReleases: "릴리스",
    navExtensions: "확장 기능",
    navSettings: "설정",
    settingsTitle: "설정",
    languageTitle: "언어",
    tabAll: "전체",
    tabIndia: "인도",
    tabGlobal: "글로벌",
    searchLanguages: "언어 검색...",
  },
  "zh-CN": {
    navFeatures: "功能",
    navPrivacy: "隐私",
    navDownload: "下载",
    navReleases: "版本",
    navExtensions: "扩展",
    navSettings: "设置",
    settingsTitle: "设置",
    languageTitle: "语言",
    tabAll: "全部",
    tabIndia: "印度",
    tabGlobal: "全球",
    searchLanguages: "搜索语言...",
  },
  ru: {
    navFeatures: "Функции",
    navPrivacy: "Конфиденциальность",
    navDownload: "Скачать",
    navReleases: "Релизы",
    navExtensions: "Расширения",
    navSettings: "Настройки",
    settingsTitle: "Настройки",
    languageTitle: "Язык",
    tabAll: "Все",
    tabIndia: "Индия",
    tabGlobal: "Глобальные",
    searchLanguages: "Поиск языков...",
  },
  pt: {
    navFeatures: "Recursos",
    navPrivacy: "Privacidade",
    navDownload: "Baixar",
    navReleases: "Versões",
    navExtensions: "Extensões",
    navSettings: "Configurações",
    settingsTitle: "Configurações",
    languageTitle: "Idioma",
    tabAll: "Todos",
    tabIndia: "Índia",
    tabGlobal: "Global",
    searchLanguages: "Buscar idiomas...",
  },
};

export function getUiStrings(languageCode: string): UiStrings {
  const partial = TRANSLATIONS[languageCode];
  if (!partial) return EN_STRINGS;
  return { ...EN_STRINGS, ...partial };
}

export function filterLanguages(tab: LanguageTab, query: string): AppLanguage[] {
  const q = query.trim().toLowerCase();
  return APP_LANGUAGES.filter((lang) => {
    const matchesTab =
      tab === "all" ||
      lang.code === SYSTEM_LANGUAGE_CODE ||
      (tab === "india" && lang.inIndia) ||
      (tab === "global" && lang.inGlobal);
    if (!matchesTab) return false;
    if (!q) return true;
    return (
      lang.englishName.toLowerCase().includes(q) ||
      lang.nativeName.toLowerCase().includes(q) ||
      lang.code.toLowerCase().includes(q)
    );
  });
}
