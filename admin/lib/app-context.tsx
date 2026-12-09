"use client";
import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { PracticeStore } from "./practice-store.ts";
import type { Store } from "./store.ts";
import { SupabaseStore } from "./supabase-store.ts";

const URL = process.env.NEXT_PUBLIC_SUPABASE_URL ?? "";
const KEY = process.env.NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY ?? "";
/** No Supabase settings: practice mode with pretend data. */
export const PRACTICE = URL === "" || KEY === "";

let client: SupabaseClient | null = null;
export function supabase(): SupabaseClient {
  client ??= createClient(URL, KEY, { auth: { flowType: "pkce", detectSessionInUrl: true, persistSession: true } });
  return client;
}

interface App {
  store: Store;
  /** Bumped after every change, so screens reload. */
  revision: number;
  changed: () => void;
}

const Ctx = createContext<App | null>(null);

export function AppProvider({ children }: { children: ReactNode }) {
  const [store, setStore] = useState<Store | null>(null);
  const [revision, setRevision] = useState(0);
  useEffect(() => { setStore(PRACTICE ? new PracticeStore() : new SupabaseStore(supabase())); }, []);
  const changed = useCallback(() => setRevision((r) => r + 1), []);
  const value = useMemo(() => (store ? { store, revision, changed } : null), [store, revision, changed]);
  if (!value) return null;
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useApp(): App {
  const v = useContext(Ctx);
  if (!v) throw new Error("useApp outside AppProvider");
  return v;
}

/** Loads data and reloads it after every change. */
export function useLoad<T>(load: (store: Store) => Promise<T>, deps: unknown[] = []): { data: T | undefined; error: string | null } {
  const { store, revision } = useApp();
  const [data, setData] = useState<T>();
  const [error, setError] = useState<string | null>(null);
  useEffect(() => {
    let live = true;
    load(store).then((d) => { if (live) { setData(d); setError(null); } }, (e) => { if (live) setError((e as Error).message); });
    return () => { live = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [store, revision, ...deps]);
  return { data, error };
}
