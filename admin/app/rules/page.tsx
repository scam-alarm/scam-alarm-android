"use client";
import { useRouter } from "next/navigation";
import { useEffect, useMemo, useState } from "react";
import { PRACTICE, useApp } from "@/lib/app-context";
import {
  addCategory, addKeywords, categoryId, type Draft, emptyDraft, isEmpty, keepKeyword, removeKeyword, setDemote,
  setWeight, splitKeywords, toChanges, whereElse,
} from "@/lib/draft";
import { evaluate, useCurrentRules } from "@/lib/evaluation-hooks";
import { applyChanges, keywordCount, type RuleSet } from "@/lib/shared";
import { categoryName, draftSummary, number } from "@/lib/words";

const DRAFT_KEY = `scam-alarm-admin-draft-${PRACTICE ? "practice" : "live"}`;
const SHOWN = 24;

const X = () => (
  <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" aria-hidden="true"><path d="M6 6l12 12M18 6L6 18" /></svg>
);

export default function RulesPage() {
  const router = useRouter();
  const { store, changed } = useApp();
  const { rules } = useCurrentRules();
  const [draft, setDraftState] = useState<Draft>(emptyDraft);
  const [selected, setSelected] = useState("gift_card_scam");
  const [query, setQuery] = useState("");
  const [showAll, setShowAll] = useState(false);
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    try { const saved = localStorage.getItem(DRAFT_KEY); if (saved) setDraftState(JSON.parse(saved)); } catch { /* start empty */ }
  }, []);
  const setDraft = (d: Draft) => { setDraftState(d); localStorage.setItem(DRAFT_KEY, JSON.stringify(d)); setError(null); };

  const changes = useMemo(() => toChanges(draft), [draft]);
  const edited = useMemo(() => {
    if (!rules) return undefined;
    try { return applyChanges(rules, changes); } catch { return rules; }
  }, [rules, changes]);

  if (!rules || !edited) return <p className="muted">Loading…</p>;

  const q = query.trim().toLowerCase();
  const categories = edited.categories.filter((c) => !q || c.id.replace(/_/g, " ").includes(q) || c.keywords.some((k) => k.includes(q)));
  const category = edited.categories.find((c) => c.id === selected) ?? edited.categories[0];
  const isNew = draft.newCategories.some((c) => c.id === category.id);
  const base = rules.categories.find((c) => c.id === category.id);
  const added = isNew ? category.keywords : draft.added[category.id] ?? [];
  const removed = draft.removed[category.id] ?? [];
  const chips = [
    ...added.map((k) => ({ k, state: "new" as const })),
    ...(base?.keywords ?? []).map((k) => ({ k, state: removed.includes(k) ? "gone" as const : "kept" as const })),
  ].filter((c) => !q || c.k.includes(q) || category.id.replace(/_/g, " ").includes(q));
  const visible = showAll ? chips : chips.slice(0, SHOWN);

  async function check() {
    setBusy(true);
    try {
      const { evaluation, error } = evaluate(rules!, changes);
      if (error) throw new Error(error);
      const id = await store.saveDraft(draftSummary(changes), changes, evaluation);
      localStorage.removeItem(DRAFT_KEY);
      setDraftState(emptyDraft());
      changed();
      router.push(`/proposals/${id}`);
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
    }
  }

  return (
    <>
      <div className="row" style={{ justifyContent: "space-between", alignItems: "flex-start" }}>
        <div className="intro" style={{ flex: "999 1 480px" }}>
          <h1>Rules</h1>
          <p>
            {edited.categories.length} categories, {number(keywordCount(edited))} keywords. What you change here becomes a draft.
            Nothing reaches phones until you check it on the test set and publish.
          </p>
        </div>
        <button className="btn ghost" onClick={() => setCreating(true)}>New category</button>
      </div>

      {creating && <NewCategoryForm rules={edited} onCancel={() => setCreating(false)} onAdd={(c) => {
        try { setDraft(addCategory(draft, edited, c)); setSelected(c.id); setCreating(false); } catch (e) { setError((e as Error).message); }
      }} />}

      <div className="cats">
        <nav aria-label="Categories" className="card">
          <label htmlFor="catsearch" className="label">Find a keyword or category</label>
          <input id="catsearch" type="search" className="input" style={{ width: "100%", marginTop: 6 }} placeholder="e.g. steam" value={query} onChange={(e) => setQuery(e.target.value)} />
          <p className="small muted" style={{ display: "flex", alignItems: "center", gap: 6, margin: "10px 0 0" }}>
            <span className="money" /> Money, codes or logins · weight · keywords
          </p>
          <ul className="catlist">
            {categories.map((c) => (
              <li key={c.id}>
                <button aria-current={c.id === category.id ? "true" : undefined} onClick={() => { setSelected(c.id); setShowAll(false); }}>
                  <span className={c.hardSignal ? "money" : "nomoney"} title={c.hardSignal ? "Money, codes or logins" : undefined} />
                  <span>{categoryName(c.id)}</span>
                  <span className="n">{c.weight} · {c.keywords.length}</span>
                </button>
              </li>
            ))}
            {categories.length === 0 && <li className="muted small">Nothing matches.</li>}
          </ul>
        </nav>

        <div className="stack">
          <section aria-labelledby="cat" className="card stack">
            <div>
              <span className="label">Category · {category.id}{isNew ? " · new" : ""}</span>
              <h2 id="cat" style={{ margin: "4px 0", fontSize: 24, letterSpacing: "-0.03em" }}>{categoryName(category.id)}</h2>
              {category.description && <p className="muted" style={{ margin: 0 }}>{category.description}</p>}
            </div>
            <div className="row" style={{ alignItems: "center" }}>
              <div className="field" style={{ width: 160 }}>
                <label htmlFor="weight">Weight (1–100)</label>
                <input id="weight" className="input" type="number" min={1} max={100} value={category.weight}
                  onChange={(e) => { const w = Math.round(Number(e.target.value)); if (w >= 1 && w <= 100) setDraft(setWeight(draft, rules, category.id, w)); }} />
              </div>
              <label className="check" style={{ flex: "1 1 320px" }}>
                <input type="checkbox" checked={category.hardSignal} disabled readOnly />
                <span>
                  <strong>Counts as money, codes or logins.</strong> Can reach high on its own, and every phrase adds the full weight.
                  {!isNew && <span className="muted small"> Set when a category is made.</span>}
                </span>
              </label>
            </div>
          </section>

          <section aria-labelledby="kw" className="card stack">
            <h2 id="kw" className="label">Keywords · {category.keywords.length}</h2>
            <AddKeywords onAdd={(list) => {
              setDraft(addKeywords(draft, edited, category.id, list));
              const elsewhere = list.flatMap((k) => whereElse(edited, k, category.id).map((c) => `“${k}” is also in ${categoryName(c)}`));
              if (elsewhere.length) setError(`Added. Note: ${elsewhere.join("; ")}.`);
            }} />
            <p className="small muted" style={{ margin: 0 }}>
              Keywords match in any order, when the words are close together. Word endings are ignored (code, codes, coded), and so are capitals.
              Already in another category? You’ll see where.
            </p>
            {error && <p className="chip warn" style={{ borderRadius: 12, padding: "10px 12px", margin: 0 }} role="status">{error}</p>}
            <div className="kw">
              {visible.map(({ k, state }) => state === "gone" ? (
                <span key={k} className="gone"><s>{k}</s><button className="keep" onClick={() => setDraft(keepKeyword(draft, category.id, k))} aria-label={`Keep ${k}`}>Keep</button></span>
              ) : (
                <span key={k} className={state === "new" ? "new" : ""}>
                  {k}{state === "new" && !isNew && <span className="tag">NEW</span>}
                  <button onClick={() => setDraft(removeKeyword(draft, category.id, k))} aria-label={state === "new" ? `Undo adding ${k}` : `Remove ${k}`}><X /></button>
                </span>
              ))}
            </div>
            {chips.length > SHOWN && (
              <button className="linkbtn" style={{ alignSelf: "flex-start" }} onClick={() => setShowAll(!showAll)}>
                {showAll ? "Show fewer" : `Show all ${chips.length}`}
              </button>
            )}
          </section>

          <Demoted rules={rules} edited={edited} draft={draft} setDraft={setDraft} />

          <section aria-labelledby="draft" className="card row" style={{ alignItems: "center", border: isEmpty(draft) ? undefined : "2px solid var(--text)" }}>
            <div className="grow" style={{ gap: 2 }}>
              <h2 id="draft" className="label" style={{ margin: 0 }}>Your draft</h2>
              <span>{isEmpty(draft) ? "No changes yet." : draftSummary(changes)}</span>
            </div>
            <button className="btn" disabled={busy || isEmpty(draft)} onClick={check}>Check on test set</button>
            <button className="btn ghost" disabled={busy || isEmpty(draft)} onClick={() => { localStorage.removeItem(DRAFT_KEY); setDraftState(emptyDraft()); }}>Discard</button>
          </section>
        </div>
      </div>
    </>
  );
}

function AddKeywords({ onAdd }: { onAdd: (keywords: string[]) => void }) {
  const [text, setText] = useState("");
  return (
    <form className="row" onSubmit={(e) => { e.preventDefault(); const list = splitKeywords(text); if (list.length) { onAdd(list); setText(""); } }}>
      <div className="field" style={{ flex: "999 1 300px" }}>
        <label htmlFor="newkw">Add keywords, one per line or separated by commas</label>
        <input id="newkw" className="input" value={text} onChange={(e) => setText(e.target.value)} placeholder="e.g. steam wallet code" />
      </div>
      <button className="btn" disabled={splitKeywords(text).length === 0}>Add</button>
    </form>
  );
}

function Demoted({ rules, edited, draft, setDraft }: { rules: RuleSet; edited: RuleSet; draft: Draft; setDraft: (d: Draft) => void }) {
  const [editing, setEditing] = useState<string | null>(null);
  const [value, setValue] = useState(0);
  const phrases = [...(edited.mobileProfile?.demotedPhrases ?? new Map<string, number>()).entries()];
  const where = (p: string) => edited.categories.filter((c) => c.keywords.includes(p)).map((c) => categoryName(c.id)).join(", ") || "Not a keyword now";
  return (
    <section aria-labelledby="chat" className="card stack">
      <div>
        <h2 id="chat" className="label" style={{ margin: 0 }}>Chat words turned down on phones</h2>
        <p className="muted" style={{ margin: "4px 0 0" }}>Keywords that also turn up in everyday texts. They add fewer points, never count as money, and some are ignored.</p>
      </div>
      <div className="scroll">
        <table className="t">
          <thead><tr><th scope="col">KEYWORD</th><th scope="col">CATEGORY</th><th scope="col">ON PHONES</th><th scope="col"><span className="sr">Action</span></th></tr></thead>
          <tbody>
            {phrases.map(([p, w]) => (
              <tr key={p}>
                <th scope="row">{p}{p in draft.demotes && <span className="tag" style={{ color: "var(--green)", marginLeft: 6 }}>CHANGED</span>}</th>
                <td>{where(p)}</td>
                <td>
                  {editing === p ? (
                    <span className="row" style={{ gap: 6, alignItems: "center" }}>
                      <label className="sr" htmlFor={`d-${p}`}>Points for {p}</label>
                      <input id={`d-${p}`} className="input" style={{ width: 90, height: 36 }} type="number" min={0} max={100} value={value} onChange={(e) => setValue(Math.round(Number(e.target.value)))} />
                      <span className="small muted">0 = ignored</span>
                    </span>
                  ) : w === 0 ? "Ignored" : `${w} points`}
                </td>
                <td style={{ textAlign: "right" }}>
                  {editing === p ? (
                    <button className="btn small" disabled={!(value >= 0 && value <= 100)} onClick={() => { setDraft(setDemote(draft, rules, p, value)); setEditing(null); }}>Save</button>
                  ) : (
                    <button className="btn ghost small" onClick={() => { setEditing(p); setValue(w); }}>Change</button>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

function NewCategoryForm({ rules, onAdd, onCancel }: { rules: RuleSet; onAdd: (c: import("@/lib/draft").NewCategory) => void; onCancel: () => void }) {
  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [weight, setWeightValue] = useState(40);
  const [hard, setHard] = useState(false);
  const [keywords, setKeywords] = useState("");
  const id = categoryId(name);
  const taken = rules.categories.some((c) => c.id === id);
  return (
    <section aria-labelledby="newcat" className="card stack dialog">
      <h2 id="newcat" style={{ margin: 0, fontSize: 20 }}>New category</h2>
      <p className="small muted" style={{ margin: 0 }}>Categories can be added but not deleted. You can remove its keywords later.</p>
      <div className="row">
        <div className="field" style={{ flex: "2 1 260px" }}>
          <label htmlFor="nc-name">Name</label>
          <input id="nc-name" className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Subscription call-back" />
          {id && <span className="small muted">Saved as {id}{taken ? " (already exists)" : ""}</span>}
        </div>
        <div className="field" style={{ width: 160 }}>
          <label htmlFor="nc-weight">Weight (1–100)</label>
          <input id="nc-weight" className="input" type="number" min={1} max={100} value={weight} onChange={(e) => setWeightValue(Math.round(Number(e.target.value)))} />
        </div>
      </div>
      <div className="field">
        <label htmlFor="nc-desc">What it catches</label>
        <input id="nc-desc" className="input" value={description} onChange={(e) => setDescription(e.target.value)} />
      </div>
      <div className="field">
        <label htmlFor="nc-kw">Keywords, one per line or separated by commas</label>
        <textarea id="nc-kw" className="input" rows={3} value={keywords} onChange={(e) => setKeywords(e.target.value)} />
      </div>
      <label className="check">
        <input type="checkbox" checked={hard} onChange={(e) => setHard(e.target.checked)} />
        <span><strong>Counts as money, codes or logins.</strong> Can reach high on its own, and every phrase adds the full weight.</span>
      </label>
      <div className="row">
        <button className="btn" disabled={!id || taken || !(weight >= 1 && weight <= 100) || splitKeywords(keywords).length === 0}
          onClick={() => onAdd({ id, description: description.trim(), weight, hardSignal: hard, keywords: splitKeywords(keywords) })}>Add to draft</button>
        <button className="btn ghost" onClick={onCancel}>Cancel</button>
      </div>
    </section>
  );
}
