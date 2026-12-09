"use client";
import { useState } from "react";
import { useApp, useLoad } from "@/lib/app-context";
import { dayAndTime, number } from "@/lib/words";

export default function VersionsPage() {
  const { store, changed } = useApp();
  const { data, error } = useLoad(async (s) => ({ versions: await s.listVersions(), live: (await s.listBlocklist()).filter((b) => b.status === "live").length }));
  const [confirm, setConfirm] = useState<number | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);
  const latest = data?.versions[0]?.version ?? null;

  async function run(f: () => Promise<number>, done: (v: number) => string) {
    setBusy(true);
    setMessage(null);
    try { const v = await f(); setMessage({ ok: true, text: done(v) }); setConfirm(null); changed(); } catch (e) { setMessage({ ok: false, text: (e as Error).message }); }
    setBusy(false);
  }

  return (
    <>
      <div className="intro">
        <h1>Versions</h1>
        <p>Every rules file phones have been sent. Each one is signed and never changes.</p>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      {message && <p className={message.ok ? "success" : "error"} role="status">{message.text}</p>}

      {data && data.versions.length === 0 && (
        <section className="card stack" aria-labelledby="first">
          <h2 id="first" className="label">Nothing published yet</h2>
          <p style={{ margin: 0 }}>Publish the rules built into the app as the first version. After that, phones can get updates.</p>
          <div><button className="btn" disabled={busy} onClick={() => run(() => store.bootstrap(), (v) => `Published version ${v}.`)}>Publish the first version</button></div>
        </section>
      )}

      {data && data.versions.length > 0 && (
        <section aria-labelledby="all" className="card">
          <h2 id="all" className="label">Published</h2>
          <div className="scroll">
            <table className="t">
              <thead><tr>
                <th scope="col">VERSION</th><th scope="col">WHAT CHANGED</th><th scope="col">KEYWORDS</th><th scope="col">BLOCKLIST</th>
                <th scope="col">BY</th><th scope="col">SENT</th><th scope="col"><span className="sr">Action</span></th>
              </tr></thead>
              <tbody>
                {data.versions.map((v) => (
                  <tr key={v.version}>
                    <th scope="row">{v.version}</th>
                    <td>{v.notes}</td>
                    <td>{number(v.keywordCount)}</td>
                    <td>{v.blocklistCount}</td>
                    <td>{v.by === "daily" ? "Daily job" : "You"}</td>
                    <td style={{ whiteSpace: "nowrap" }}>{dayAndTime(v.publishedAt)}</td>
                    <td style={{ textAlign: "right" }}>
                      {v.version === latest ? <span className="chip good">On phones now</span>
                        : <button className="btn ghost small" disabled={busy} onClick={() => setConfirm(v.version)}>Roll back to this</button>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>
      )}

      {confirm !== null && latest !== null && (
        <section role="dialog" aria-labelledby="confirm" className="card stack dialog">
          <h2 id="confirm" style={{ margin: 0, fontSize: 20 }}>Roll back to version {confirm}?</h2>
          <p style={{ margin: 0 }}>
            This sends version {confirm}’s keywords and weights again as version {latest + 1}. The {data?.live ?? 0} live blocklist entries stay. Phones switch the next time they check.
          </p>
          <div className="row">
            <button className="btn" disabled={busy} onClick={() => run(() => store.rollback(confirm), (v) => `Version ${confirm}’s rules are now published as version ${v}.`)}>Roll back</button>
            <button className="btn ghost" disabled={busy} onClick={() => setConfirm(null)}>Cancel</button>
          </div>
        </section>
      )}
    </>
  );
}
