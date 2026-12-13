"use client";

/**
 * fIPTV: Untertitel-Synchronisierung im Player (Windows/Web).
 * - automatisch: misst, wann gesprochen wird, und passt die Verzögerung an (mit „Rückgängig“)
 * - per Knopfdruck: nächsten Satz zeigen, beim Hören „Jetzt gehört!“ drücken
 */
import { useEffect, useRef, useState, type RefObject } from "react";
import { cueFileSpans, isExternalSubtitleTrack } from "@/lib/playerSubtitles";
import { startSubAutoSync } from "@/lib/fiptvSubAutoSync";

export const TAP_SYNC_EVENT = "fiptv:tapsync";
export function openTapSync() {
  if (typeof window !== "undefined") window.dispatchEvent(new Event(TAP_SYNC_EVENT));
}

function seconds(ms: number) {
  return `${ms > 0 ? "+" : ""}${(ms / 1000).toFixed(1).replace(".", ",")} s`;
}

function clean(text: string | undefined) {
  return (text ?? "").replace(/<[^>]+>/g, "").trim() || "…";
}

export function FiptvSubSync({ videoRef, track, liveTv, syncKey, delayMs, changeDelay }: {
  videoRef: RefObject<HTMLVideoElement | null>;
  track: TextTrack | null;
  liveTv: boolean;
  syncKey: string;
  delayMs: number;
  changeDelay: (next: number) => void;
}) {
  const delayRef = useRef(delayMs);
  delayRef.current = delayMs;
  const changeRef = useRef(changeDelay);
  changeRef.current = changeDelay;
  const [note, setNote] = useState<{ text: string; undoTo: number | null } | null>(null);
  const [tap, setTap] = useState<{ spans: { start: number; end: number; text: string }[]; index: number } | null>(null);
  const [tapError, setTapError] = useState<string | null>(null);

  // automatisch
  useEffect(() => {
    const video = videoRef.current;
    if (!video || !track || liveTv || !isExternalSubtitleTrack(track)) return undefined;
    return startSubAutoSync({
      video, track, key: syncKey,
      getDelayMs: () => delayRef.current,
      onResult: ({ offsetMs }) => {
        const before = delayRef.current;
        changeRef.current(offsetMs);
        setNote({ text: `Untertitel automatisch angepasst: ${seconds(offsetMs)}`, undoTo: before });
      }
    });
  }, [videoRef, track, liveTv, syncKey]);

  useEffect(() => {
    if (!note) return undefined;
    const timer = window.setTimeout(() => setNote(null), note.undoTo === null ? 3500 : 9000);
    return () => window.clearTimeout(timer);
  }, [note]);

  // per Knopfdruck
  useEffect(() => {
    const open = () => {
      const video = videoRef.current;
      if (!video || !track || !(track.cues?.length)) {
        setTapError("Bitte zuerst einen Untertitel einschalten.");
        setTap(null);
        return;
      }
      const spans = cueFileSpans(track, delayRef.current);
      const now = video.currentTime;
      let index = spans.findIndex((s) => s.start + delayRef.current / 1000 >= now - 0.5);
      if (index < 0) index = spans.length - 1;
      setTapError(null);
      setTap({ spans, index });
    };
    window.addEventListener(TAP_SYNC_EVENT, open);
    return () => window.removeEventListener(TAP_SYNC_EVENT, open);
  }, [videoRef, track]);

  const heard = () => {
    const video = videoRef.current;
    const span = tap?.spans[tap.index];
    if (!video || !span) return;
    const next = Math.round(Math.max(-120_000, Math.min(120_000, (video.currentTime - span.start) * 1000)));
    const before = delayRef.current;
    changeDelay(next);
    setTap(null);
    setNote({ text: `Untertitel-Verzögerung: ${seconds(next)}`, undoTo: before });
  };
  const move = (by: number) => setTap((t) => t ? { ...t, index: Math.max(0, Math.min(t.spans.length - 1, t.index + by)) } : t);

  useEffect(() => {
    if (!tap) return undefined;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Enter") { e.preventDefault(); e.stopPropagation(); heard(); }
      else if (e.key === "ArrowRight" || e.key === "ArrowDown") { e.preventDefault(); e.stopPropagation(); move(1); }
      else if (e.key === "ArrowLeft" || e.key === "ArrowUp") { e.preventDefault(); e.stopPropagation(); move(-1); }
      else if (e.key === "Escape" || e.key === "Backspace") { e.preventDefault(); e.stopPropagation(); setTap(null); }
    };
    window.addEventListener("keydown", onKey, true);
    return () => window.removeEventListener("keydown", onKey, true);
  });

  return (
    <>
      {tap || tapError ? (
        <div className="fiptv-tapsync" role="dialog" aria-label="Per Knopfdruck synchronisieren">
          <strong>Per Knopfdruck synchronisieren</strong>
          {tapError ? (
            <>
              <p>{tapError}</p>
              <div className="fiptv-tapsync-buttons"><button type="button" autoFocus onClick={() => setTapError(null)}>Schließen</button></div>
            </>
          ) : tap ? (
            <>
              <p className="fiptv-tapsync-hint">Klicke „Jetzt gehört!“ (oder Enter), sobald du diesen Satz hörst:</p>
              <p className="fiptv-tapsync-line">„{clean(tap.spans[tap.index]?.text)}“</p>
              <p className="fiptv-tapsync-next">Nächster Satz: {clean(tap.spans[tap.index + 1]?.text)}</p>
              <div className="fiptv-tapsync-buttons">
                <button type="button" onClick={() => move(-1)}>◀ Vorheriger</button>
                <button type="button" className="is-primary" autoFocus onClick={heard}>Jetzt gehört!</button>
                <button type="button" onClick={() => move(1)}>Nächster ▶</button>
                <button type="button" onClick={() => setTap(null)}>Abbrechen</button>
              </div>
            </>
          ) : null}
        </div>
      ) : null}
      {note ? (
        <div className="fiptv-subsync-note" role="status">
          <span>{note.text}</span>
          {note.undoTo !== null ? (
            <button type="button" onClick={() => { changeDelay(note.undoTo!); setNote({ text: `Zurückgesetzt: ${seconds(note.undoTo!)}`, undoTo: null }); }}>Rückgängig</button>
          ) : null}
        </div>
      ) : null}
    </>
  );
}
