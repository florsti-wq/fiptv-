"use client";
// fIPTV: Ton-Schalter direkt im Player (Sprache hervorheben, Nachtmodus) – wirken sofort.
import { useEffect, useState } from "react";
import { Check } from "lucide-react";
import { DIALOGUE_LABELS, dialogueLevel, nightModeEnabled, setDialogueLevel, setNightMode, subscribeEffects } from "@/lib/fiptvEffects";

export function FiptvAudioFxRows() {
  const [, bump] = useState(0);
  useEffect(() => subscribeEffects(() => bump((v) => v + 1)), []);
  const level = dialogueLevel();
  const night = nightModeEnabled();
  return (
    <>
      <p className="player-panel-section-title" style={{ margin: "14px 12px 4px", fontSize: 12, opacity: 0.7, textTransform: "uppercase", letterSpacing: 1 }}>Ton</p>
      <button type="button" className={`player-panel-row ${level > 0 ? "is-active" : ""}`} onClick={() => setDialogueLevel((level + 1) % 3)}>
        <span className="player-row-icon">{level > 0 ? <Check size={17} /> : ""}</span>
        <span><strong>Sprache hervorheben: {DIALOGUE_LABELS[level]}</strong><em>Dialoge lauter, Musik und Effekte leiser – klicken zum Umschalten</em></span>
      </button>
      <button type="button" className={`player-panel-row ${night ? "is-active" : ""}`} onClick={() => setNightMode(!night)}>
        <span className="player-row-icon">{night ? <Check size={17} /> : ""}</span>
        <span><strong>Nachtmodus: {night ? "An" : "Aus"}</strong><em>Laute und leise Stellen angleichen</em></span>
      </button>
    </>
  );
}
