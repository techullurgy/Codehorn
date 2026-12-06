"use client";

import { AuthResult, loginAction, registerAction } from "@/src/actions/auth";
import Link from "next/link";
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
    "w-full bg-zinc-950 border border-zinc-800 rounded-lg py-2 px-3 text-sm text-zinc-100 focus:outline-none focus:border-zinc-600";

  return (
    <div className="min-h-screen flex items-center justify-center bg-zinc-950 text-zinc-100 px-4">
      <form
        onSubmit={submit}
        className="w-full max-w-sm bg-zinc-900 border border-zinc-800 rounded-xl p-6 space-y-4"
      >
        <h1 className="text-lg font-bold">
          {isLogin ? "Log in to CodeHorn" : "Create your CodeHorn account"}
        </h1>
        {isLogin ? (
          <input
            name="login"
            id="auth-login"
            placeholder="Username or email"
            autoComplete="username"
            required
            className={input}
          />
        ) : (
          <>
            <input
              name="username"
              id="auth-username"
              placeholder="Username"
              autoComplete="username"
              required
              minLength={3}
              className={input}
            />
            <input
              name="email"
              id="auth-email"
              type="email"
              placeholder="Email"
              autoComplete="email"
              required
              className={input}
            />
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
          <p id="auth-error" role="alert" className="text-xs text-rose-400">
            {error}
          </p>
        )}
        <button
          type="submit"
          id="auth-submit"
          disabled={pending}
          className="w-full py-2 rounded-lg bg-zinc-100 text-zinc-900 text-sm font-semibold disabled:opacity-50"
        >
          {pending ? "Please wait…" : isLogin ? "Log in" : "Sign up"}
        </button>
        <p className="text-xs text-zinc-500">
          {isLogin ? "No account yet? " : "Already registered? "}
          <Link
            href={isLogin ? "/register" : "/login"}
            className="text-zinc-300 underline"
          >
            {isLogin ? "Sign up" : "Log in"}
          </Link>
          {" · "}
          <Link href="/problems" className="text-zinc-300 underline">
            Browse problems
          </Link>
        </p>
      </form>
    </div>
  );
};
