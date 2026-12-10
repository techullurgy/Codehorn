"use client";

import { ProfileForm as Form, updateMyProfile } from "@/src/actions/profile";
import { UserProfile } from "@/src/types/Profile";
import { useRouter } from "next/navigation";
import { useState, useTransition } from "react";

const input = "w-full bg-zinc-950 border border-zinc-800 rounded-lg px-3 py-2 text-sm text-zinc-100 focus:outline-none focus:border-brand";

export const ProfileForm = ({ profile }: { profile: UserProfile }) => {
  const router = useRouter();
  const [form, setForm] = useState<Form>({
    fullName: profile.fullName ?? "",
    bio: profile.bio ?? "",
    githubUrl: profile.githubUrl ?? "",
    linkedInUrl: profile.linkedInUrl ?? "",
  });
  const [status, setStatus] = useState<{ ok: boolean; text: string } | null>(null);
  const [pending, start] = useTransition();
  const set = (k: keyof Form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setForm({ ...form, [k]: e.target.value });

  return (
    <form
      id="profile-form"
      className="surface p-5 flex flex-col gap-4"
      onSubmit={(e) => {
        e.preventDefault();
        start(async () => {
          const r = await updateMyProfile(form);
          setStatus(r.ok === false ? { ok: false, text: r.message } : { ok: true, text: "Profile saved" });
          router.refresh();
        });
      }}
    >
      <h2 className="text-base font-extrabold tracking-tight">Edit profile</h2>
      <label className="flex flex-col gap-1 text-xs text-zinc-400">
        Full name
        <input id="profile-fullname" className={input} value={form.fullName} onChange={set("fullName")} maxLength={80} />
      </label>
      <label className="flex flex-col gap-1 text-xs text-zinc-400">
        About you
        <textarea id="profile-bio" className={`${input} min-h-20`} value={form.bio} onChange={set("bio")} maxLength={500} />
      </label>
      <label className="flex flex-col gap-1 text-xs text-zinc-400">
        GitHub
        <input id="profile-github" className={input} value={form.githubUrl} onChange={set("githubUrl")} placeholder="https://github.com/you" />
      </label>
      <label className="flex flex-col gap-1 text-xs text-zinc-400">
        LinkedIn
        <input id="profile-linkedin" className={input} value={form.linkedInUrl} onChange={set("linkedInUrl")} placeholder="https://linkedin.com/in/you" />
      </label>
      <div className="flex items-center gap-3">
        <button id="profile-save" disabled={pending} className="btn-brand text-sm px-5 py-2 rounded-lg disabled:opacity-50">
          {pending ? "Saving…" : "Save"}
        </button>
        {status && (
          <span id="profile-status" role="status" className={`text-xs ${status.ok ? "text-emerald-400" : "text-rose-400"}`}>
            {status.text}
          </span>
        )}
      </div>
    </form>
  );
};
