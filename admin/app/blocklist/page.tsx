"use client";
import { useState } from "react";
import { useApp, useLoad } from "@/lib/app-context";
import { cleanBlocklistValue } from "@/lib/store";
import type { BlocklistEntry } from "@/lib/types";
import { dayMonth } from "@/lib/words";

function how(e: BlocklistEntry): string {
  switch (e.source) {
    case "trusted_feed": return `Trusted feed${e.feedName ? ` · ${e.feedName}` : ""}`;
    case "households": return `Found by ${e.householdReports} ${e.householdReports === 1 ? "household" : "households"}`;
    case "jon": return "Added by you";
    case "agent": return "Suggested by AI agent";
  }
}

/** "+447700900123" -> "+44 7700 900123" for UK mobiles; everything else as stored. */
const show = (e: BlocklistEntry) => (e.kind === "sender" && /^\+447\d{9}$/.test(e.value) ? `${e.value.slice(0, 3)} ${e.value.slice(3, 7)} ${e.value.slice(7)}` : e.value);

export default function BlocklistPage() {
  const { store, changed } = useApp();
  const { data, error } = useLoad((s) => s.listBlocklist());
  const [entry, setEntry] = useState("");
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  async function run(f: () => Promise<void>, done: string) {
    setBusy(true);
    setMessage(null);
    try { await f(); changed(); setMessage({ ok: true, text: done }); } catch (e) { setMessage({ ok: false, text: (e as Error).message }); }
    setBusy(false);
  }

  async function add(ev: React.FormEvent) {
    ev.preventDefault();
    const clean = cleanBlocklistValue(entry);
    if (!clean) return setMessage({ ok: false, text: "That isn’t a web domain (like fake-parcel.com) or a sender (like +44 7700 900999)." });
    await run(() => store.addBlocklist(clean.kind, clean.value), `${clean.value} is live. Phones get it in the next daily update.`);
    setEntry("");
  }

  const live = data?.filter((e) => e.status === "live") ?? [];
  const waiting = data?.filter((e) => e.status === "pending") ?? [];
  const removed = data?.filter((e) => e.status === "removed") ?? [];

  return (
    <>
      <div className="intro">
        <h1>Blocklist</h1>
        <p>Entries from a trusted feed or found by 3 or more households go live on their own. Phones get them in the daily update. Remove any you don’t trust: a removed entry stays removed.</p>
      </div>
      <form onSubmit={add} className="card row">
        <div className="field" style={{ flex: "999 1 320px" }}>
          <label htmlFor="entry">Add a web domain or sender</label>
          <input id="entry" className="input" value={entry} onChange={(e) => setEntry(e.target.value)} placeholder="e.g. fake-parcel-fee.com or +44 7700 900999" />
        </div>
        <button className="btn" disabled={busy || entry.trim() === ""}>Add as live</button>
      </form>
      {message && <p className={message.ok ? "success" : "error"} role="status">{message.text}</p>}
      {error && <p className="error" role="alert">{error}</p>}
      <Table id="live" title={`Live on phones · ${live.length}`} rows={live}
        status={() => <span className="chip good">Live</span>}
        action={(e) => <button className="btn danger small" disabled={busy} onClick={() => run(() => store.remove(e.id), `${e.value} removed. It stays removed.`)}>Remove</button>} />
      <Table id="wait" title={`Not live yet · ${waiting.length}`} rows={waiting}
        status={(e) => <span className="chip warn">{e.source === "households" ? `Needs ${Math.max(1, 3 - e.householdReports)} more` : "Waiting"}</span>}
        action={(e) => <button className="btn ghost small" disabled={busy} onClick={() => run(() => store.makeLive(e.id), `${e.value} is live.`)}>Make live</button>} />
      <Table id="removed" title={`Removed · ${removed.length}`} rows={removed}
        status={() => <span className="chip">Removed by you</span>}
        action={() => <span className="small muted">Stays removed</span>} />
      <p className="small muted">Households send only the web domain or sender, never the message.</p>
    </>
  );

}

function Table({ id, title, rows, status, action }: {
  id: string; title: string; rows: BlocklistEntry[];
  status: (e: BlocklistEntry) => React.ReactNode; action: (e: BlocklistEntry) => React.ReactNode;
}) {
  return (
    <section aria-labelledby={id} className="card">
      <h2 id={id} className="label">{title}</h2>
      {rows.length === 0 ? <p className="muted">None.</p> : (
        <div className="scroll">
          <table className="t">
            <thead><tr>
              <th scope="col">WEB DOMAIN OR SENDER</th><th scope="col">TYPE</th><th scope="col">HOW IT GOT HERE</th>
              <th scope="col">STATUS</th><th scope="col">ADDED</th><th scope="col"><span className="sr">Action</span></th>
            </tr></thead>
            <tbody>
              {rows.map((e) => (
                <tr key={e.id}>
                  <th scope="row">{show(e)}</th>
                  <td>{e.kind === "domain" ? "Web domain" : "Sender"}</td>
                  <td>{how(e)}</td>
                  <td>{status(e)}</td>
                  <td>{dayMonth(e.createdAt)}</td>
                  <td style={{ textAlign: "right" }}>{action(e)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}
