"use client";

import { AuthResult, loginAction, registerAction } from "@/src/actions/auth";
import Link from "next/link";
import { LogoMark, Wordmark } from "./Logo";
import { useRouter } from "next/navigation";
import { FormEvent, useState } from "react";

export const AuthForm = ({ mode }: { mode: "login" | "register" }) => {
  const router = useRouter();
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);
  const isLogin = mode === "login";

  const submit = async (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const form = new FormData(e.currentTarget);
    const value = (name: string) => String(form.get(name) ?? "").trim();
    setPending(true);
    setError(null);
    const result: AuthResult = isLogin
      ? await loginAction(value("login"), String(form.get("password") ?? ""))
      : await registerAction(
          value("username"),
          value("email"),
          String(form.get("password") ?? ""),
        );
    setPending(false);
    if (result.ok === false) return setError(result.message);
    router.push("/problems");
    router.refresh();
  };

  const input =
    "w-full bg-zinc-950 border border-zinc-800 rounded-xl py-2.5 px-3.5 text-sm text-zinc-100 placeholder-zinc-600 focus:outline-none focus:border-brand focus:ring-2 focus:ring-brand/25 transition";

  return (
    <div className="min-h-screen grid lg:grid-cols-2 bg-zinc-950 text-zinc-100">
      {/* Brand side */}
      <aside className="hidden lg:flex flex-col justify-between p-12 bg-brand text-brand-ink relative overflow-hidden">
        <div className="flex items-center gap-2.5">
          <span className="inline-flex w-9 h-9 rounded-xl bg-brand-ink text-brand items-center justify-center">
            <svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round">
              <path d="M3 9l11-4v14L3 15z" /><path d="M14 8.5c3 .5 5 1.8 6 3.5-1 1.7-3 3-6 3.5" /><path d="M6 15l1.2 4.5" />
            </svg>
          </span>
          <span className="font-extrabold text-xl tracking-tight">CodeHorn</span>
        </div>
        <div className="space-y-4 relative z-10">
          <h2 className="text-5xl font-extrabold leading-[1.05] tracking-tight">
            Write code.<br />Hear it land.
          </h2>
          <p className="max-w-sm text-base font-medium opacity-80">
            Solve problems in JavaScript, Python, C++ and Java, judged on every hidden testcase.
          </p>
        </div>
        <div className="absolute -right-24 -bottom-24 w-96 h-96 rounded-full border-[48px] border-brand-ink/10" />
        <div className="absolute -right-4 -bottom-4 w-52 h-52 rounded-full border-[28px] border-brand-ink/10" />
      </aside>

      {/* Form side */}
      <main className="flex items-center justify-center px-5 py-10">
        <form onSubmit={submit} className="w-full max-w-sm space-y-4">
          <Link href="/problems" className="lg:hidden flex items-center gap-2.5 mb-6">
            <LogoMark />
            <Wordmark />
          </Link>
          <div className="space-y-1 pb-2">
            <h1 className="text-2xl font-extrabold tracking-tight">
              {isLogin ? "Welcome back" : "Create your account"}
            </h1>
            <p className="text-sm text-zinc-500">
              {isLogin ? "Log in to keep your progress and streak." : "Track what you solved and keep your streak."}
            </p>
          </div>
          {isLogin ? (
            <input name="login" id="auth-login" placeholder="Username or email" autoComplete="username" required className={input} />
          ) : (
            <>
              <input name="username" id="auth-username" placeholder="Username" autoComplete="username" required minLength={3} className={input} />
              <input name="email" id="auth-email" type="email" placeholder="Email" autoComplete="email" required className={input} />
            </>
          )}
          <input
            name="password"
            id="auth-password"
            type="password"
            placeholder="Password"
            autoComplete={isLogin ? "current-password" : "new-password"}
            required
            minLength={isLogin ? undefined : 8}
            className={input}
          />
          {error && (
            <p id="auth-error" role="alert" className="text-xs text-rose-400 bg-rose-500/10 border border-rose-500/20 rounded-lg px-3 py-2">
              {error}
            </p>
          )}
          <button type="submit" id="auth-submit" disabled={pending} className="btn-brand w-full py-2.5 rounded-xl text-sm disabled:opacity-50">
            {pending ? "Please wait…" : isLogin ? "Log in" : "Sign up"}
          </button>
          <p className="text-xs text-zinc-500 text-center">
            {isLogin ? "No account yet? " : "Already registered? "}
            <Link href={isLogin ? "/register" : "/login"} className="text-zinc-100 font-semibold underline decoration-brand decoration-2 underline-offset-4">
              {isLogin ? "Sign up" : "Log in"}
            </Link>
            {" · "}
            <Link href="/problems" className="text-zinc-300 hover:text-zinc-100">
              Browse problems
            </Link>
          </p>
        </form>
      </main>
    </div>
  );
};
