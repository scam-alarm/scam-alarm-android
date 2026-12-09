"use client";
import Link from "next/link";
import { usePathname } from "next/navigation";
import type { ReactNode } from "react";
import { PRACTICE, supabase, useApp, useLoad } from "@/lib/app-context";
import { PracticeStore } from "@/lib/practice-store";

const SECTIONS = [
  { href: "/", label: "Proposals" },
  { href: "/rules", label: "Rules" },
  { href: "/blocklist", label: "Blocklist" },
  { href: "/versions", label: "Versions" },
];

export function Shell({ children }: { children: ReactNode }) {
  const path = usePathname();
  const { store, changed } = useApp();
  const { data } = useLoad(async (s) => ({
    live: await s.liveRules(),
    waiting: (await s.listProposals()).filter((p) => p.status === "pending" || p.status === "draft").length,
  }));
  const current = (href: string) => (href === "/" ? path === "/" || path.startsWith("/proposals") : path.startsWith(href));
  return (
    <>
      {PRACTICE && (
        <div className="practice" role="note">
          <div className="practice-in">
            <span>PRACTICE MODE: pretend data in this browser. Nothing reaches phones.</span>
            <button className="linkbtn" onClick={() => { (store as PracticeStore).reset(); changed(); }}>Start again</button>
          </div>
        </div>
      )}
      <header className="header">
        <div className="header-in">
          <div className="brand">
            <img src="/logo.svg" alt="Scam Alarm" />
            <span className="label">Rules admin</span>
          </div>
          <nav aria-label="Sections" className="nav">
            {SECTIONS.map((s) => (
              <Link key={s.href} href={s.href} aria-current={current(s.href) ? "page" : undefined}>
                {s.label}
                {s.href === "/" && data && data.waiting > 0 && <span className="badge" aria-label={`${data.waiting} waiting`}>{data.waiting}</span>}
              </Link>
            ))}
          </nav>
          {data && (
            <span role="status" className="label live-status" style={{ color: data.live ? "var(--green)" : "var(--amber)" }}>
              <span className={data.live ? "dot" : "dot amber"} />
              {data.live ? `Phones on version ${data.live.version}` : "Nothing published yet"}
            </span>
          )}
          {!PRACTICE && <button className="linkbtn small" onClick={() => supabase().auth.signOut()}>Sign out</button>}
        </div>
      </header>
      <main className="main">{children}</main>
    </>
  );
}
