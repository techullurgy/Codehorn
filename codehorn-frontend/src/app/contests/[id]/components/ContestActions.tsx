"use client";

import { registerForContest, unregisterFromContest } from "@/src/actions/contests";
import { ContestDetail } from "@/src/types/Contest";
import { useRouter } from "next/navigation";
import Link from "next/link";
import { useState, useTransition } from "react";

/** Register / unregister, or the reason why not. */
export const ContestActions = ({ contest, loggedIn }: { contest: ContestDetail; loggedIn: boolean }) => {
  const router = useRouter();
  const [message, setMessage] = useState<string | null>(null);
  const [pending, start] = useTransition();

  const run = (action: () => ReturnType<typeof registerForContest>) =>
    start(async () => {
      const r = await action();
      setMessage(r.ok === false ? r.message : null);
      router.refresh();
    });

  let body: React.ReactNode;
  if (contest.status === "CANCELLED") {
    body = <p className="text-sm text-rose-400" id="contest-note">This contest was cancelled.</p>;
  } else if (contest.status === "ENDED") {
    body = <p className="text-sm text-zinc-400" id="contest-note">This contest is over. You can still solve its problems for practice.</p>;
  } else if (!loggedIn) {
    body = (
      <p className="text-sm text-zinc-400" id="contest-note">
        <Link href="/login" id="contest-login-link" className="underline text-zinc-100">Log in</Link> to register.
      </p>
    );
  } else if (contest.registered) {
    body = (
      <div className="flex items-center gap-3 flex-wrap">
        <span id="contest-registered-badge" className="px-3 py-1 rounded-full text-xs font-bold bg-emerald-500/10 text-emerald-400 border border-emerald-500/30">
          You are registered
        </span>
        {contest.registrationOpen && (
          <button
            id="contest-unregister-btn"
            disabled={pending}
            onClick={() => run(() => unregisterFromContest(contest.id))}
            className="text-xs font-semibold text-zinc-300 border border-zinc-700 rounded-lg px-3 py-1.5 hover:bg-zinc-800 disabled:opacity-50"
          >
            Unregister
          </button>
        )}
      </div>
    );
  } else if (contest.registrationOpen) {
    body = (
      <button id="contest-register-btn" disabled={pending} onClick={() => run(() => registerForContest(contest.id))} className="btn-brand text-sm px-5 py-2 rounded-lg disabled:opacity-50">
        {pending ? "Registering…" : "Register"}
      </button>
    );
  } else {
    body = <p className="text-sm text-amber-400" id="contest-note">Registration is closed.</p>;
  }

  return (
    <div className="flex flex-col gap-2" id="contest-actions">
      {body}
      {message && (
        <p role="alert" id="contest-error" className="text-xs text-rose-400">
          {message}
        </p>
      )}
    </div>
  );
};
