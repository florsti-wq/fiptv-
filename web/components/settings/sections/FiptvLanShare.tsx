"use client";
// fIPTV: nur in der Windows-App – fIPTV im Heimnetz freigeben, damit Samsung-TV, iPhone usw.
// fIPTV im Browser über diesen PC öffnen können (Zugangscode je Gerät einmal).
import { useEffect, useState } from "react";
import { Group, Row, Status, Toggle } from "../ui";

type LanState = { enabled: boolean; running: boolean; code: string; addresses: string[] };
type LanApi = { lanGet(): Promise<LanState>; lanSet(on: boolean): Promise<boolean>; lanRenew(): Promise<boolean> };

function lanApi(): LanApi | null {
  if (typeof window === "undefined") return null;
  const api = (window as unknown as { fiptvDesktop?: Partial<LanApi> }).fiptvDesktop;
  return api?.lanGet && api.lanSet && api.lanRenew ? (api as LanApi) : null;
}

export function FiptvLanShare() {
  const api = lanApi();
  const [state, setState] = useState<LanState | null>(null);
  const [qr, setQr] = useState("");
  const reload = async () => { if (api) setState(await api.lanGet()); };
  useEffect(() => { void reload(); }, []); // eslint-disable-line react-hooks/exhaustive-deps
  const address = state?.addresses[0] ?? "";
  useEffect(() => {
    if (!address || !state?.enabled) { setQr(""); return; }
    void import("qrcode").then((QRCode) => QRCode.toDataURL(address, { margin: 1, width: 220 })).then(setQr).catch(() => setQr(""));
  }, [address, state?.enabled]);
  if (!api) return null;

  return (
    <Group title="Im Heimnetz freigeben" description="Samsung-Fernseher, iPhone, iPad oder andere Computer öffnen fIPTV im Browser über diesen PC. Funktioniert nur zu Hause im selben WLAN und nur, solange dieser PC an ist und die fIPTV-App läuft.">
      <Row id="fiptv-lan" label="Im Heimnetz freigeben" hint="Beim ersten Einschalten fragt Windows, ob fIPTV im Netzwerk erreichbar sein darf – „Private Netzwerke“ erlauben.">
        <Toggle label="Im Heimnetz freigeben" value={Boolean(state?.enabled)} onChange={async (on) => { await api.lanSet(on); await reload(); }} />
        {state?.enabled && (state.running ? <Status tone="ok">Läuft</Status> : <Status tone="warn">Startet nicht – Port 38920 belegt?</Status>)}
      </Row>
      {state?.enabled && (
        <>
          <Row id="fiptv-lan-address" label="Adresse" hint="Diese Adresse im Browser des Fernsehers oder iPhones eingeben (oder den QR-Code mit dem iPhone scannen)." stack>
            <div style={{ display: "flex", gap: 20, alignItems: "center", flexWrap: "wrap" }}>
              {qr && <img src={qr} alt="QR-Code der Adresse" width={160} height={160} style={{ borderRadius: 8, background: "#fff" }} />}
              <div style={{ display: "flex", flexDirection: "column", gap: 6 }}>
                {state.addresses.length === 0 && <span>Kein Heimnetz gefunden – ist der PC mit dem WLAN/LAN verbunden?</span>}
                {state.addresses.map((a) => <strong key={a} style={{ fontSize: 22, userSelect: "all" }}>{a}</strong>)}
              </div>
            </div>
          </Row>
          <Row id="fiptv-lan-code" label="Zugangscode" hint="Jedes Gerät fragt einmal nach diesem Code. „Neuer Code“ meldet alle Geräte ab.">
            <strong style={{ fontSize: 26, letterSpacing: 6 }}>{state.code}</strong>
            <button type="button" className="st-btn" onClick={async () => { await api.lanRenew(); await reload(); }}>Neuer Code</button>
          </Row>
        </>
      )}
    </Group>
  );
}
