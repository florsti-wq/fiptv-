// fIPTV Sofort-Sync: ein Kanal je Konto. Gespeichert wird nichts. Die Verbindungen „schlafen“
// (Hibernation), damit nur im Moment einer Änderung Rechenzeit anfällt – passt in den Gratis-Tarif.
import { DurableObject } from "cloudflare:workers";

export const PROTOCOL = "fiptv-live";
const MAX_DEVICES = 40;

export class AccountLive extends DurableObject {
  constructor(ctx, env) {
    super(ctx, env);
    this.ctx.setWebSocketAutoResponse(new WebSocketRequestResponsePair("ping", "pong"));
  }

  async fetch() {
    const open = this.ctx.getWebSockets();
    if (open.length >= MAX_DEVICES) { try { open[0].close(1013, "Zu viele Geräte"); } catch { /* schon zu */ } }
    const pair = new WebSocketPair();
    this.ctx.acceptWebSocket(pair[1]);
    return new Response(null, { status: 101, webSocket: pair[0], headers: { "sec-websocket-protocol": PROTOCOL } });
  }

  async changed({ origin, kind }) {
    const message = JSON.stringify({ type: "changed", origin, kind });
    for (const socket of this.ctx.getWebSockets()) { try { socket.send(message); } catch { /* schon zu */ } }
  }

  async webSocketMessage() { /* Geräte hören hier nur zu */ }

  async webSocketClose(socket, code) {
    try { socket.close(code === 1005 || code === 1006 ? 1000 : code); } catch { /* schon zu */ }
  }
}

/** GET /live – die Eintrittskarte kommt als zweites Unterprotokoll, andere Kopfzeilen kann ein Browser nicht setzen. */
export async function openLive(request, env, verifyTicket) {
  if (request.headers.get("upgrade")?.toLowerCase() !== "websocket") return new Response("WebSocket erwartet", { status: 426 });
  const [protocol, ticket] = (request.headers.get("sec-websocket-protocol") || "").split(",").map((value) => value.trim());
  const account = protocol === PROTOCOL ? verifyTicket(ticket) : null;
  if (!account) return new Response("Unauthorized", { status: 401 });
  return env.ACCOUNT_LIVE.get(env.ACCOUNT_LIVE.idFromName(account)).fetch(request);
}
