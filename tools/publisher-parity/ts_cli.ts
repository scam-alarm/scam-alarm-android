// TypeScript side of the parity check. Mirrors two rules-cli commands:
//   apply <rules.json> <proposal.json> <out.json> <version>   (same output lines as Kotlin)
//   sign  <rules.json> <private-key> <sig-out>
//   explain-all <rules.json> <messages.json>                 (same lines as Kotlin)
//   evaluate <rules.json> <testset.json> <proposal.json>     (same lines and exit code as Kotlin)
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
  } else {
    throw new Error(`Unknown command ${cmd}`);
  }
} catch (e) {
  console.error(`Error: ${(e as Error).message}`);
  Deno.exit(2);
}
