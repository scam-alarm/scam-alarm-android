// TypeScript side of the parity check. Mirrors two rules-cli commands:
//   apply <rules.json> <proposal.json> <out.json> <version>   (same output lines as Kotlin)
//   sign  <rules.json> <private-key> <sig-out>
//   explain-all <rules.json> <messages.json>                 (same lines as Kotlin)
//   evaluate <rules.json> <testset.json> <proposal.json>     (same lines and exit code as Kotlin)
//   publish-dir <out-dir> <private-key> <bundled.json> <proposal.json>
//       runs the real publisher: bootstrap with the bundled rules, then publishes the proposal,
//       writing the bucket's files (manifest.json, v<N>/rules.json) into out-dir
import { handle, type Store } from "../../backend/supabase/functions/publish-rules/publisher.ts";
import { explainLines, MobileScorer } from "../../backend/supabase/functions/_shared/scorer.ts";
import { evaluateChanges, evaluationLines, parseTestSet } from "../../backend/supabase/functions/_shared/evaluate.ts";
import { applyChanges, checkChanges, contentProblems, importPrivateKey, keywordCount, parseRules, signRawBase64, toV2Json } from "../../backend/supabase/functions/_shared/rules.ts";

const [cmd, ...a] = Deno.args;
try {
  if (cmd === "apply") {
    const rules = parseRules(await Deno.readTextFile(a[0]));
    const proposal = JSON.parse(await Deno.readTextFile(a[1]));
    const result = { ...applyChanges(rules, checkChanges(proposal.changes)), version: Number(a[3]), publishedAt: null };
    const problems = contentProblems(result, rules);
    if (problems.length) {
      problems.forEach((p) => console.log(`FAIL: ${p}`));
      Deno.exit(1);
    }
    await Deno.writeTextFile(a[2], toV2Json(result));
    console.log(`Wrote version ${result.version} with ${keywordCount(result)} keywords`);
  } else if (cmd === "sign") {
    const key = await importPrivateKey((await Deno.readTextFile(a[1])).trim());
    await Deno.writeTextFile(a[2], (await signRawBase64(await Deno.readFile(a[0]) as Uint8Array<ArrayBuffer>, key)) + "\n");
  } else if (cmd === "explain-all") {
    const scorer = new MobileScorer(parseRules(await Deno.readTextFile(a[0])));
    for (const m of JSON.parse(await Deno.readTextFile(a[1])).messages) {
      console.log(`== ${m.id}`);
      explainLines(scorer.score(m.text, { senderDomain: m.sender_domain, displayName: m.display_name, address: m.address }))
        .forEach((l) => console.log(l));
    }
  } else if (cmd === "evaluate") {
    const rules = parseRules(await Deno.readTextFile(a[0]));
    const messages = parseTestSet(await Deno.readTextFile(a[1]));
    const proposal = JSON.parse(await Deno.readTextFile(a[2]));
    const e = evaluateChanges(rules, checkChanges(proposal.changes), messages);
    evaluationLines(e, { id: proposal.id, summary: proposal.summary ?? "" }).forEach((l) => console.log(l));
    Deno.exit(e.pass ? 0 : 1);
  } else if (cmd === "publish-dir") {
    const [dir, keyFile, bundledFile, proposalFile] = a;
    const key = await importPrivateKey((await Deno.readTextFile(keyFile)).trim());
    const proposal = JSON.parse(await Deno.readTextFile(proposalFile));
    const rows: Parameters<Store["insertVersion"]>[0][] = [];
    const store: Store = {
      latestVersion: () => Promise.resolve(rows.at(-1) ?? null),
      version: (v) => Promise.resolve(rows.find((r) => r.version === v) ?? null),
      readFile: async (p) => await Deno.readFile(`${dir}/${p}`) as Uint8Array<ArrayBuffer>,
      writeFile: async (p, bytes) => {
        await Deno.mkdir(`${dir}/${p}`.replace(/\/[^/]*$/, ""), { recursive: true });
        await Deno.writeFile(`${dir}/${p}`, bytes);
      },
      insertVersion: (r) => { rows.push(r); return Promise.resolve(); },
      proposal: () => Promise.resolve({ id: "p", slug: proposal.id, status: "approved", changes: proposal.changes }),
      markProposalPublished: () => Promise.resolve(),
      liveBlocklist: () => Promise.resolve({ domains: [], senders: [] }),
      setBlocklist: () => Promise.resolve(),
    };
    const now = new Date("2026-12-10T09:30:00Z");
    for (const req of [{ action: "bootstrap" as const, rules: await Deno.readTextFile(bundledFile) }, { action: "publish" as const, proposal_id: "p" }]) {
      const r = await handle(req, store, key, "jon", now);
      if (!r.ok) throw new Error(r.reasons.join(" "));
    }
    console.log(`Published version ${rows.at(-1)!.version}`);
  } else {
    throw new Error(`Unknown command ${cmd}`);
  }
} catch (e) {
  console.error(`Error: ${(e as Error).message}`);
  Deno.exit(2);
}
