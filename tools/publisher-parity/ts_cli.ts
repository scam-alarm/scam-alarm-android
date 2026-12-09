// TypeScript side of the parity check. Mirrors two rules-cli commands:
//   apply <rules.json> <proposal.json> <out.json> <version>   (same output lines as Kotlin)
//   sign  <rules.json> <private-key> <sig-out>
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
  } else {
    throw new Error(`Unknown command ${cmd}`);
  }
} catch (e) {
  console.error(`Error: ${(e as Error).message}`);
  Deno.exit(2);
}
