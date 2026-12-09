"use client";
import Link from "next/link";
import { useParams, useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import { useApp, useLoad } from "@/lib/app-context";
import { evaluate, messageText, useCurrentRules } from "@/lib/evaluation-hooks";
import { applyChanges, type ChangeRow, keywordCount, REQUIRED_CATEGORIES } from "@/lib/shared";
import { describeChange, number, shortDay, sourceLabel, splitSummary } from "@/lib/words";

const Tick = () => (
  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#027A48" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M5 12l5 5 9-10" /></svg>
);
const Cross = () => (
  <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#B42318" strokeWidth="2.6" strokeLinecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
);

export default function ReviewPage() {
  const { id } = useParams<{ id: string }>();
  const router = useRouter();
  const { store, changed } = useApp();
  const { rules, version } = useCurrentRules();
  const { data: p, error } = useLoad((s) => s.getProposal(id), [id]);
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ ok: boolean; text: string } | null>(null);

  const result = useMemo(() => (rules && p ? evaluate(rules, p.changes) : null), [rules, p]);
  const e = result?.evaluation ?? null;
  const after = useMemo(() => {
    try { return rules && p ? applyChanges(rules, p.changes) : null; } catch { return null; }
  }, [rules, p]);

  if (error) return <p className="error" role="alert">{error}</p>;
  if (p === null) return <p>That proposal doesn’t exist. <Link href="/">All proposals</Link></p>;
  if (!p || !rules) return <p className="muted">Loading…</p>;

  const open = p.status === "pending" || p.status === "draft" || p.status === "approved";
  const { title, body } = splitSummary(p.summary);
  const nextVersion = (version ?? rules.version) + 1;

  async function act(kind: "publish" | "reject" | "discard") {
    setBusy(true);
    setMessage(null);
    try {
      if (kind === "publish") {
        const v = await store.approveAndPublish(p!.id, note);
        setMessage({ ok: true, text: `Published as version ${v}. Phones pick it up the next time they check.` });
      } else if (kind === "reject") {
        await store.reject(p!.id, note);
        setMessage({ ok: true, text: "Rejected. Nothing changed on phones." });
      } else {
        await store.discard(p!.id);
        changed();
        router.push("/rules");
        return;
      }
      changed();
    } catch (err) {
      setMessage({ ok: false, text: `Not published: ${(err as Error).message}` });
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <Link href="/" style={{ display: "inline-flex", alignItems: "center", gap: 6, fontWeight: 700, textDecoration: "none" }}>
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M15 6l-6 6 6 6" /></svg>
        All proposals
      </Link>
      <div className="intro">
        <span className="label">
          {sourceLabel(p.source)} · {shortDay(p.createdAt)} · {p.status === "draft" ? "DRAFT" : p.status === "pending" ? "WAITING FOR YOU" : p.status.toUpperCase()}
        </span>
        <h1>{title}</h1>
        {body && <p>{body}</p>}
      </div>

      <div className="two">
        <div className="stack">
          <section aria-labelledby="changes" className="card stack">
            <h2 id="changes" className="label">What changes</h2>
            {p.changes.map((c, i) => {
              const d = describeChange(c, rules);
              return (
                <div key={i} className="stack" style={{ gap: 8 }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: 16 }}>{d.title}</div>
                    {d.detail && <div className="muted">{d.detail}</div>}
                  </div>
                  {d.keywords && (
                    <div className="kw">
                      {d.keywords.map((k) => <span key={k} className={`plain ${c.op === "remove_keywords" || c.op === "blocklist_remove" ? "gone" : ""}`}>{k}</span>)}
                    </div>
                  )}
                </div>
              );
            })}
            {p.status === "draft" && <Link href="/rules" className="small" style={{ fontWeight: 700 }}>Edit on the Rules screen</Link>}
          </section>

          <section aria-labelledby="results" className="card stack">
            <h2 id="results" className="label">On the test set</h2>
            {result?.error && <p className="error">This proposal doesn’t fit today’s rules: {result.error}</p>}
            {e && (
              <>
                <div className="result">
                  <div className="box"><b>{e.now.scamsFound} → {e.after.scamsFound}</b><span className="label">of {e.now.scams} scams found</span></div>
                  <div className="box"><b>{e.now.mistakes} → {e.after.mistakes}</b><span className="label">of {e.now.everyday} everyday flagged</span></div>
                </div>
                <Rows title="Newly found" rows={e.newlyFound} />
                <Rows title="Newly flagged by mistake" rows={e.newlyFlagged} warn />
                <Rows title="Scams no longer found" rows={e.noLongerFound} warn />
                <Rows title="Mistakes fixed" rows={e.mistakesFixed} />
                <Rows title="Score changed, same result" rows={e.scoreChanged} hideEmpty />
                <Rows title="Still missed" rows={e.stillMissed} />
              </>
            )}
          </section>

          {p.evidence.length > 0 && (
            <section aria-labelledby="evidence" className="card">
              <h2 id="evidence" className="label">Why it’s suggested</h2>
              <ul style={{ margin: 0, paddingLeft: 20 }}>
                {p.evidence.map((x, i) => (
                  <li key={i}>
                    {x.url && /^https:\/\//.test(x.url) && <><a href={x.url} target="_blank" rel="noopener noreferrer nofollow">{new URL(x.url).hostname}</a>: </>}
                    {x.note}
                  </li>
                ))}
              </ul>
            </section>
          )}
        </div>

        <aside className="side" aria-label="Checks and decision">
          <section aria-labelledby="checks" className="card">
            <h2 id="checks" className="label">Phone’s update checks</h2>
            {e && (
              <ul className="checks">
                {e.problems.length === 0 ? (
                  <>
                    <li><Tick />Becomes version {nextVersion}, newer than {nextVersion - 1}</li>
                    <li><Tick />All {REQUIRED_CATEGORIES.length} required categories</li>
                    {after && <li><Tick />Keywords {number(keywordCount(rules))} → {number(keywordCount(after))}</li>}
                    <li><Tick />Weights and thresholds valid</li>
                  </>
                ) : e.problems.map((x) => <li key={x}><Cross />{x}</li>)}
              </ul>
            )}
          </section>

          <section aria-labelledby="decide" className="card stack">
            <h2 id="decide" className="label">Your decision</h2>
            {message && <p className={message.ok ? "success" : "error"} role="status">{message.text}</p>}
            {open ? (
              <>
                <div className="field">
                  <label htmlFor="note">Note (optional)</label>
                  <textarea id="note" className="input" rows={3} placeholder="Why you approved or rejected it" value={note} onChange={(x) => setNote(x.target.value)} />
                </div>
                {e && e.regressions > 0 && (
                  <p className="chip warn" style={{ borderRadius: 12, padding: "10px 12px" }}>
                    {e.regressions} test {e.regressions === 1 ? "message gets" : "messages get"} a wrong result with this. You can still publish.
                  </p>
                )}
                {version === null && (
                  <p className="chip warn" style={{ borderRadius: 12, padding: "10px 12px" }}>
                    Nothing is published yet. Publish the first version on the <Link href="/versions">Versions</Link> screen, then come back.
                  </p>
                )}
                <button className="btn green" disabled={busy || !e || e.problems.length > 0 || version === null} onClick={() => act("publish")}>Approve and publish</button>
                <button className="btn ghost" disabled={busy} onClick={() => act(p.status === "draft" ? "discard" : "reject")}>
                  {p.status === "draft" ? "Discard draft" : "Reject"}
                </button>
                <p className="small muted" style={{ margin: 0 }}>
                  Publishing signs version {nextVersion}. Phones pick it up the next time they check, and keep version {nextVersion - 1} if anything is wrong.
                </p>
              </>
            ) : (
              <p style={{ margin: 0 }}>
                {p.status === "published" ? `Published${p.publishedVersion ? ` as version ${p.publishedVersion}` : ""}.` : "Rejected."}
                {p.reviewNote && <><br /><span className="muted">Note: {p.reviewNote}</span></>}
              </p>
            )}
          </section>
        </aside>
      </div>
    </>
  );
}

function Rows({ title, rows, warn, hideEmpty }: { title: string; rows: ChangeRow[]; warn?: boolean; hideEmpty?: boolean }) {
  if (hideEmpty && rows.length === 0) return null;
  return (
    <div className="box" style={{ background: warn && rows.length ? "var(--amber-bg)" : undefined }}>
      <span className="label" style={{ color: warn && rows.length ? "var(--amber)" : undefined }}>{title}</span>
      {rows.length === 0 ? <span>None</span> : rows.map((r) => (
        <div key={r.id} style={{ display: "flex", flexWrap: "wrap", gap: "2px 12px", justifyContent: "space-between" }}>
          <span className="msg">“{messageText(r.id)}”</span>
          <span style={{ fontWeight: 700, whiteSpace: "nowrap" }}>{r.before.level} {r.before.score} → {r.after.level} {r.after.score}</span>
        </div>
      ))}
    </div>
  );
}
