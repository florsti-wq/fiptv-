/** fIPTV „Für dich“-Banner (nach ARVIO 2.6): an/aus pro Gerät. */
import { useSyncExternalStore } from "react";

const KEY = "fiptv.forYouBanner";
const listeners = new Set<() => void>();

export function forYouBannerOn(): boolean {
  if (typeof window === "undefined") return true;
  try { return localStorage.getItem(KEY) !== "0"; } catch { return true; }
}

export function setForYouBanner(on: boolean) {
  try { localStorage.setItem(KEY, on ? "1" : "0"); } catch { /* egal */ }
  listeners.forEach((l) => l());
}

export function useForYouBanner(): boolean {
  return useSyncExternalStore(
    (l) => { listeners.add(l); return () => { listeners.delete(l); }; },
    forYouBannerOn,
    () => true,
  );
}
