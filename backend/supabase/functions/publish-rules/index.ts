// Supabase Edge Function "publish-rules": signs and publishes the phone's rules file.
//
// Secrets (Supabase > Edge Functions > Secrets):
//   RULES_SIGNING_KEY      base64 PKCS#8 P-256 private key from `rules-cli keygen` (never commit it)
//   RULES_PUBLIC_KEY       base64 SPKI public key, the same one built into the app (a safety check)
//   PUBLISHER_CRON_SECRET  long random text; the daily job sends it in the x-publisher-cron-secret header
// SUPABASE_URL, SUPABASE_ANON_KEY and SUPABASE_SERVICE_ROLE_KEY are provided by Supabase.
//
// Calls (POST, JSON body):
//   {"action":"bootstrap","rules":"<the bundled scam_rules_v2.json text>"}  admin, first time only
//   {"action":"publish","proposal_id":"<uuid>"}                           admin, approved proposals only
//   {"action":"rollback","version":7}                                     admin
//   {"action":"daily"}                                                    daily job (cron secret)

import { createClient, type SupabaseClient } from "npm:@supabase/supabase-js@2";
import { importPrivateKey } from "../_shared/rules.ts";
import { type Blocklist, handle, type Request, type Store, type VersionRow } from "./publisher.ts";

const BUCKET = "rules";
const ALLOWED_ORIGINS = ["https://admin.scam-alarm.com", "http://localhost:3000"];

function cors(origin: string | null): Record<string, string> {
  return {
    "Access-Control-Allow-Origin": origin && ALLOWED_ORIGINS.includes(origin) ? origin : ALLOWED_ORIGINS[0],
    "Access-Control-Allow-Headers": "authorization, content-type, apikey, x-client-info",
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Vary": "Origin",
  };
}

function env(name: string): string {
  const v = Deno.env.get(name);
  if (!v) throw new Error(`Missing secret ${name}`);
  return v;
}

function supabaseStore(db: SupabaseClient): Store {
  const check = <T>(r: { data: T; error: { message: string } | null }): T => {
    if (r.error) throw new Error(r.error.message);
    return r.data;
  };
  return {
    async latestVersion() {
      return check(await db.from("rule_versions").select("*").order("version", { ascending: false }).limit(1).maybeSingle()) as VersionRow | null;
    },
    async version(v) {
      return check(await db.from("rule_versions").select("*").eq("version", v).maybeSingle()) as VersionRow | null;
    },
    async readFile(path) {
      const blob = check(await db.storage.from(BUCKET).download(path)) as Blob;
      return new Uint8Array(await blob.arrayBuffer());
    },
    async writeFile(path, bytes, contentType, cacheControl) {
      check(await db.storage.from(BUCKET).upload(path, bytes, { contentType, cacheControl, upsert: path === "manifest.json" }));
    },
    async insertVersion(row) {
      check(await db.from("rule_versions").insert(row));
    },
    async proposal(id) {
      return check(await db.from("proposals").select("id, slug, status, changes").eq("id", id).maybeSingle());
    },
    async markProposalPublished(id, _version, userId) {
      check(await db.from("proposals").update({ status: "published", reviewed_by: userId, reviewed_at: new Date().toISOString() }).eq("id", id));
    },
    async liveBlocklist() {
      const rows = check(await db.from("blocklist_entries").select("kind, value").eq("status", "live")) as { kind: string; value: string }[];
      return {
        domains: rows.filter((r) => r.kind === "domain").map((r) => r.value),
        senders: rows.filter((r) => r.kind === "sender").map((r) => r.value),
      };
    },
    async setBlocklist(add: Blocklist, remove: Blocklist, userId) {
      const adds = [
        ...add.domains.map((value) => ({ kind: "domain", value })),
        ...add.senders.map((value) => ({ kind: "sender", value })),
      ].map((r) => ({ ...r, source: "jon", status: "live", removed_at: null, removed_by: null }));
      if (adds.length) check(await db.from("blocklist_entries").upsert(adds, { onConflict: "kind,value" }));
      for (const [kind, values] of [["domain", remove.domains], ["sender", remove.senders]] as const) {
        if (values.length) {
          check(await db.from("blocklist_entries").update({ status: "removed", removed_by: userId })
            .eq("kind", kind).in("value", values));
        }
      }
    },
  };
}

async function verifier(publicKeyBase64: string) {
  const raw = Uint8Array.from(atob(publicKeyBase64.replace(/\s+/g, "")), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("spki", raw, { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
  return (bytes: Uint8Array<ArrayBuffer>, signature: string) =>
    crypto.subtle.verify({ name: "ECDSA", hash: "SHA-256" }, key,
      Uint8Array.from(atob(signature), (c) => c.charCodeAt(0)), bytes);
}

Deno.serve(async (request) => {
  const headers = { ...cors(request.headers.get("origin")), "Content-Type": "application/json" };
  const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status, headers });
  if (request.method === "OPTIONS") return new Response("ok", { headers });
  if (request.method !== "POST") return reply(405, { ok: false, reasons: ["POST only"] });

  try {
    const body = (await request.json()) as Request;
    const url = env("SUPABASE_URL");
    let userId: string | null = null;

    if (body.action === "daily") {
      if (request.headers.get("x-publisher-cron-secret") !== env("PUBLISHER_CRON_SECRET")) {
        return reply(401, { ok: false, reasons: ["Not allowed"] });
      }
    } else {
      // Signed-in admins only: check the caller's own login against public.is_admin().
      const asUser = createClient(url, env("SUPABASE_ANON_KEY"), {
        global: { headers: { Authorization: request.headers.get("Authorization") ?? "" } },
      });
      const { data: user } = await asUser.auth.getUser();
      const { data: isAdmin } = await asUser.rpc("is_admin");
      if (!user?.user || isAdmin !== true) return reply(401, { ok: false, reasons: ["Not allowed"] });
      userId = user.user.id;
    }

    const service = createClient(url, env("SUPABASE_SERVICE_ROLE_KEY"), { auth: { persistSession: false } });
    const key = await importPrivateKey(env("RULES_SIGNING_KEY"));
    const result = await handle(body, supabaseStore(service), key, userId, new Date(), await verifier(env("RULES_PUBLIC_KEY")));
    return reply(result.ok ? 200 : result.status, result);
  } catch (e) {
    console.error(e);
    return reply(500, { ok: false, reasons: [(e as Error).message] });
  }
});
