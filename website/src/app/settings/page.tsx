import type { Metadata } from "next";
import { SettingsContent } from "@/components/SettingsContent";

export const metadata: Metadata = {
  title: "Settings — Glimpse",
  description:
    "Select your preferred language from all 20 Indian and global languages synced with the Glimpse Android app.",
};

export default function SettingsPage() {
  return <SettingsContent />;
}
