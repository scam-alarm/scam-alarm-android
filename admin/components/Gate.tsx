"use client";
// Sign-in (Jon, 9 Dec 2026): an email link, then the passkey, every time. Row-level security
// and the publish function also check the passkey was used (is_admin() needs 'aal2').
import type { Factor, Session } from "@supabase/supabase-js";
import { type ReactNode, useCallback, useEffect, useState } from "react";
import { PRACTICE, supabase } from "@/lib/app-context";

type Step =
  | { kind: "loading" }
  | { kind: "email" }
  | { kind: "passkey"; factor: Factor | null }
  | { kind: "not-admin"; email: string }
  | { kind: "in" };

export function Gate({ children }: { children: ReactNode }) {
  if (PRACTICE) return <>{children}</>;
  return <RealGate>{children}</RealGate>;
}

function RealGate({ children }: { children: ReactNode }) {
  const [step, setStep] = useState<Step>({ kind: "loading" });

  const decide = useCallback(async (session: Session | null) => {
    const db = supabase();
    if (!session) return setStep({ kind: "email" });
    const { data: aal } = await db.auth.mfa.getAuthenticatorAssuranceLevel();
    if (aal?.currentLevel !== "aal2") {
      const { data: factors } = await db.auth.mfa.listFactors();
      const passkey = factors?.all.find((f) => f.factor_type === "webauthn" && f.status === "verified") ?? null;
      return setStep({ kind: "passkey", factor: passkey });
    }
    const { data: isAdmin } = await db.rpc("is_admin");
    setStep(isAdmin ? { kind: "in" } : { kind: "not-admin", email: session.user.email ?? "" });
  }, []);

  useEffect(() => {
    const db = supabase();
    db.auth.getSession().then(({ data }) => decide(data.session));
    const { data: sub } = db.auth.onAuthStateChange((event, session) => {
      if (event === "SIGNED_IN" || event === "SIGNED_OUT" || event === "MFA_CHALLENGE_VERIFIED") void decide(session);
    });
    return () => sub.subscription.unsubscribe();
  }, [decide]);

  switch (step.kind) {
    case "loading": return <Centre><p className="muted">Checking you are signed in…</p></Centre>;
    case "email": return <EmailStep />;
    case "passkey": return <PasskeyStep factor={step.factor} onDone={async () => decide((await supabase().auth.getSession()).data.session)} />;
    case "not-admin": return (
      <Centre>
        <h1>Not an admin</h1>
        <p>{step.email} can’t use the rules admin. Ask Jon to add you.</p>
        <button className="btn ghost" onClick={() => supabase().auth.signOut()}>Sign out</button>
      </Centre>
    );
    case "in": return <>{children}</>;
  }
}

function Centre({ children }: { children: ReactNode }) {
  return (
    <div className="center">
      <div className="signin">
        <img src="/logo.svg" alt="Scam Alarm" style={{ height: 34, width: "auto", alignSelf: "flex-start" }} />
        <span className="label">Rules admin</span>
        {children}
      </div>
    </div>
  );
}

function EmailStep() {
  const [email, setEmail] = useState("");
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  async function send(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    // shouldCreateUser false: only people Jon has already added can get a link.
    const { error } = await supabase().auth.signInWithOtp({
      email: email.trim(), options: { emailRedirectTo: window.location.origin + "/", shouldCreateUser: false },
    });
    setBusy(false);
    if (error) setError("That email can’t sign in here.");
    else setSent(true);
  }
  return (
    <Centre>
      <h1>Sign in</h1>
      {sent ? (
        <p className="success">Check your email for a sign-in link. Then use your passkey.</p>
      ) : (
        <form onSubmit={send} className="stack">
          <div className="field">
            <label htmlFor="email">Your email</label>
            <input id="email" className="input" type="email" autoComplete="email" required value={email} onChange={(e) => setEmail(e.target.value)} />
          </div>
          {error && <p className="error" role="alert">{error}</p>}
          <button className="btn" disabled={busy}>Email me a sign-in link</button>
        </form>
      )}
    </Centre>
  );
}

function PasskeyStep({ factor, onDone }: { factor: Factor | null; onDone: () => void }) {
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  async function go() {
    setBusy(true);
    setError(null);
    const mfa = supabase().auth.mfa;
    const { error } = factor
      ? await mfa.webauthn.authenticate({ factorId: factor.id, webauthn: {} })
      : await mfa.webauthn.register({ friendlyName: `Passkey ${new Date().toISOString().slice(0, 10)}`, webauthn: {} });
    setBusy(false);
    if (error) setError(factor ? "Your passkey didn’t work. Try again." : "Couldn’t set up a passkey. Try again.");
    else onDone();
  }
  return (
    <Centre>
      <h1>{factor ? "Use your passkey" : "Set up your passkey"}</h1>
      <p className="muted">
        {factor
          ? "Use Face ID, your fingerprint or your security key. Publishing rules needs it every time."
          : "First time here: save a passkey on this device (Face ID, fingerprint or a security key). You’ll need it every time you sign in."}
      </p>
      {error && <p className="error" role="alert">{error}</p>}
      <button className="btn" onClick={go} disabled={busy}>{factor ? "Use passkey" : "Set up passkey"}</button>
      <button className="linkbtn" onClick={() => supabase().auth.signOut()}>Sign out</button>
    </Centre>
  );
}
