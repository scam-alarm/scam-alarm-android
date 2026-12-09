"use client";
import Link from "next/link";
import { useMemo } from "react";
import { useLoad } from "@/lib/app-context";
import { evaluate, testTotals, useCurrentRules } from "@/lib/evaluation-hooks";
import type { RuleSet } from "@/lib/shared";
import type { Proposal } from "@/lib/types";
import { resultChips, shortDay, sourceLabel, splitSummary } from "@/lib/words";

export default function ProposalsPage() {
  const { rules } = useCurrentRules();
  const { data, error } = useLoad(async (s) => ({ proposals: await s.listProposals(), blocklist: await s.listBlocklist() }));
  const now = useMemo(() => (rules ? testTotals(rules) : null), [rules]);
  const waiting = data?.proposals.filter((p) => p.status === "pending" || p.status === "draft") ?? [];
  const decided = data?.proposals.filter((p) => p.status === "published" || p.status === "rejected") ?? [];
  const liveCount = data?.blocklist.filter((b) => b.status === "live").length ?? 0;

  return (
    <>
      <div className="intro">
        <h1>Proposals</h1>
        <p>Keyword, weight and category changes go live only when you approve them.</p>
      </div>
      {error && <p className="error" role="alert">{error}</p>}
      <div className="stats">
        <div className="stat"><b className={waiting.length ? "red" : ""}>{waiting.length}</b><span className="label">Waiting for you</span></div>
        <div className="stat"><b>{now ? `${now.scamsFound}/${now.scams}` : "…"}</b><span className="label">Test scams found now</span></div>
        <div className="stat"><b>{now ? `${now.mistakes}/${now.everyday}` : "…"}</b><span className="label">Everyday texts flagged</span></div>
        <div className="stat"><b>{liveCount}</b><span className="label">Blocklist entries live</span></div>
      </div>

      <section aria-labelledby="waiting" className="card">
        <h2 id="waiting" className="label red">Waiting for you</h2>
        {data && waiting.length === 0 && <p className="muted">Nothing waiting. New proposals from the AI agent show up here.</p>}
        <ul className="list">
          {waiting.map((p) => <Waiting key={p.id} p={p} rules={rules} />)}
        </ul>
      </section>

      <section aria-labelledby="decided" className="card">
        <h2 id="decided" className="label">Recently decided</h2>
        {data && decided.length === 0 && <p className="muted">None yet.</p>}
        <ul className="list">
          {decided.slice(0, 10).map((p) => (
            <li key={p.id} style={{ padding: "14px 0" }}>
              <Link href={`/proposals/${p.id}`} style={{ flex: "999 1 360px", fontWeight: 700, fontSize: 15 }}>{splitSummary(p.summary).title}</Link>
              <span className={`chip ${p.status === "published" ? "good" : ""}`}>
                {p.status === "published" ? `Published${p.publishedVersion ? ` · version ${p.publishedVersion}` : ""}` : `Rejected${p.reviewNote ? ` · ${p.reviewNote}` : ""}`}
              </span>
              <span className="label">{shortDay(p.reviewedAt ?? p.createdAt)}</span>
            </li>
          ))}
        </ul>
      </section>

      <p className="small muted">Proposals are checked against made-up test messages only. No one’s real messages are stored here.</p>
    </>
  );
}

function Waiting({ p, rules }: { p: Proposal; rules: RuleSet | undefined }) {
    const e = useMemo(() => (rules ? evaluate(rules, p.changes) : null), [p, rules]);
    const { title, body } = splitSummary(p.summary);
    return (
      <li>
        <div className="grow">
          <span className="label">{sourceLabel(p.source)} · {p.status === "draft" ? "DRAFT" : "WAITING"} · {shortDay(p.createdAt)}</span>
          <span className="title">{title}</span>
          {body && <span className="msg">{body}</span>}
          <span className="chips">
            {e?.evaluation && resultChips(e.evaluation).map((c) => <span key={c.text} className={`chip ${c.tone}`}>{c.text}</span>)}
            {e?.error && <span className="chip bad">Doesn’t fit the rules: {e.error}</span>}
          </span>
        </div>
        <Link href={`/proposals/${p.id}`} className={p.status === "draft" ? "btn ghost" : "btn"} style={{ flex: "1 0 auto" }}>Review</Link>
      </li>
    );
}
