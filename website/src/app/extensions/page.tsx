import type { Metadata } from "next";
import { ExtensionsContent } from "@/components/ExtensionsContent";

export const metadata: Metadata = {
  title: "Extensions & Plugins — Glimpse",
  description:
    "Explore Glimpse's optional Extensions & Plugins system — designed to extend the app without bloating core features.",
};

export default function ExtensionsPage() {
  return <ExtensionsContent />;
}
