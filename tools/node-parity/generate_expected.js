#!/usr/bin/env node
// Produces core/src/test/resources/expected_scores.json by running the Chrome
// extension's own scorer (function K from content.js) on samples.json.
//
//   node tools/node-parity/generate_expected.js                       # uses the verbatim copy
//   node tools/node-parity/generate_expected.js extension-reference/content.js
//
// With a content.js path, the scorer and the keyword rules are read straight out
// of that file (read-only), and the script fails if its rules differ from
// core/src/main/resources/scam_rules.json. content.js is never modified.
"use strict";
const fs = require("fs");
const path = require("path");

const ROOT = path.resolve(__dirname, "..", "..");
const RULES_PATH = path.join(ROOT, "core/src/main/resources/scam_rules.json");
const SAMPLES_PATH = path.join(__dirname, "samples.json");
const OUT_PATH = path.join(ROOT, "core/src/test/resources/expected_scores.json");

function between(src, startMarker, endMarker) {
  const s = src.indexOf(startMarker);
  if (s < 0) throw new Error("marker not found in content.js: " + startMarker);
  const e = src.indexOf(endMarker, s);
  if (e < 0) throw new Error("marker not found in content.js: " + endMarker);
  return src.slice(s, e);
}

function fromContentJs(file) {
  const src = fs.readFileSync(file, "utf8");
  const lit = between(src, 'JSON.parse("', '");function e(t)').slice("JSON.parse(".length) + '"';
  const rules = JSON.parse(JSON.parse(lit));
  const segC = between(src, "var C=Object.entries(t)", "function q(){");
  const segK = between(src, "function K(t){", "function V(t){");
  return { rules, segC, segK, source: path.basename(file) };
}

function fromVendoredCopy() {
  const v = require("./extension_scorer_v22.js");
  return {
    rules: JSON.parse(fs.readFileSync(RULES_PATH, "utf8")),
    segC: v.SEGMENT_C,
    segK: v.SEGMENT_K,
    source: "tools/node-parity/extension_scorer_v22.js (verbatim copy)",
  };
}

// Minimal stand-ins for the two Babel helpers the bundled code calls.
const M = (arr) => arr;
const P = (arr) => {
  let i = 0;
  return {
    s() { i = 0; },
    n() { return i < arr.length ? { done: false, value: arr[i++] } : { done: true }; },
    e(err) { throw err; },
    f() {},
  };
};

function buildScorer({ rules, segC, segK }) {
  // eslint-disable-next-line no-new-func
  return new Function("t", "M", "P", segC + "\n" + segK + "\nreturn K;")(rules, M, P);
}

const arg = process.argv[2];
const loaded = arg ? fromContentJs(arg) : fromVendoredCopy();

if (arg) {
  const bundled = JSON.parse(fs.readFileSync(RULES_PATH, "utf8"));
  if (JSON.stringify(bundled) !== JSON.stringify(loaded.rules)) {
    console.error("MISMATCH: scam_rules.json differs from the rules inside " + arg);
    process.exit(1);
  }
  const v = require("./extension_scorer_v22.js");
  if (v.SEGMENT_C !== loaded.segC || v.SEGMENT_K !== loaded.segK) {
    console.error("MISMATCH: extension_scorer_v22.js differs from the scorer inside " + arg);
    process.exit(1);
  }
  console.log("OK: rules and scorer match " + arg);
}

const K = buildScorer(loaded);
const samples = JSON.parse(fs.readFileSync(SAMPLES_PATH, "utf8"));
const cases = samples.map((s) => {
  const r = K(s.text, s.options || {});
  return { id: s.id, kind: s.kind, text: s.text, options: s.options || {}, score: r.score, level: r.level, matches: r.matches };
});
fs.writeFileSync(
  OUT_PATH,
  JSON.stringify({ generatedBy: "tools/node-parity/generate_expected.js", scorerSource: loaded.source, cases }, null, 2) + "\n"
);
for (const c of cases) console.log(String(c.score).padStart(4), c.level.padEnd(6), c.kind.padEnd(8), c.id);
console.log("wrote " + path.relative(ROOT, OUT_PATH) + " (" + cases.length + " cases)");

// Host names as JavaScript's URL parser gives them (null where it throws), for LinkAnalyser.hostOf.
const URLS_OUT = path.join(ROOT, "core/src/test/resources/expected_hosts.json");
const urls = JSON.parse(fs.readFileSync(path.join(__dirname, "url_samples.json"), "utf8"));
const hosts = urls.map((u) => {
  let host = null;
  try { host = new URL(u).hostname; } catch (e) { host = null; }
  return { url: u, host };
});
fs.writeFileSync(URLS_OUT, JSON.stringify({ generatedBy: "tools/node-parity/generate_expected.js", node: process.version, cases: hosts }, null, 2) + "\n");
for (const h of hosts) console.log("  " + h.url.padEnd(34) + " -> " + h.host);
console.log("wrote " + path.relative(ROOT, URLS_OUT) + " (" + hosts.length + " cases)");
