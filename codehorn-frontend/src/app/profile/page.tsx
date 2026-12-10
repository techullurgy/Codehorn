import { getMyDashboard } from "@/src/actions/profile";
import { getSession } from "@/src/actions/auth";
import { formatDate } from "@/src/libs/format";
import { getDiffColor } from "@/src/app/utils/get-diff-color";
import { ExternalLink, Flame, ListChecks, Trophy } from "lucide-react";
import Link from "next/link";
import { redirect } from "next/navigation";
import { ProfileForm } from "./ProfileForm";

export const dynamic = "force-dynamic";

const Card = ({ id, label, value, hint }: { id: string; label: string; value: string | number; hint?: string }) => (
  <div className="surface p-4" id={id}>
    <div className="text-[11px] uppercase tracking-wider text-zinc-500">{label}</div>
    <div className="text-2xl font-extrabold font-mono mt-1" data-testid="value">{value}</div>
    {hint && <div className="text-[11px] text-zinc-500 mt-0.5">{hint}</div>}
  </div>
);

/** Last 12 weeks, oldest first, one column per week. */
function weeks(activity: Record<string, number>) {
  const today = new Date();
  const end = Date.UTC(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate());
  const start = end - (12 * 7 - 1) * 86400000;
  const cols: { date: string; count: number }[][] = [];
  for (let w = 0; w < 12; w++) {
    cols.push(
      Array.from({ length: 7 }, (_, d) => {
        const date = new Date(start + (w * 7 + d) * 86400000).toISOString().slice(0, 10);
        return { date, count: activity[date] ?? 0 };
      }),
    );
  }
  return cols;
}

export default async function ProfilePage() {
  const session = await getSession();
  if (!session) redirect("/login");
  const d = await getMyDashboard();
  if (!d) {
    return (
      <div className="p-8 text-zinc-400" id="profile-unavailable">
        Your profile could not be loaded right now.
      </div>
    );
  }
  const { profile } = d;
  const shade = (n: number) => (n === 0 ? "bg-zinc-800" : n < 2 ? "bg-brand/40" : n < 4 ? "bg-brand/70" : "bg-brand");

  return (
    <div className="flex-1 bg-zinc-950 text-zinc-100 flex flex-col px-4 md:px-6 py-5 md:py-6 gap-6" id="profile-page">
      <header className="surface brand-glow p-5 md:p-6 flex flex-col sm:flex-row sm:items-center gap-5">
        <div className="w-16 h-16 rounded-full bg-brand text-brand-ink flex items-center justify-center text-xl font-extrabold shrink-0">
          {profile.username.slice(0, 2).toUpperCase()}
        </div>
        <div className="flex-1 min-w-0">
          <h1 className="text-2xl font-extrabold tracking-tight" id="profile-username">{profile.username}</h1>
          {profile.fullName && <div className="text-sm text-zinc-300" id="profile-fullname-text">{profile.fullName}</div>}
          <div className="text-xs text-zinc-500">{profile.email} · joined {formatDate(profile.joinedAt)}</div>
          {profile.bio && <p className="text-sm text-zinc-400 mt-2" id="profile-bio-text">{profile.bio}</p>}
          <div className="flex gap-4 mt-2 text-xs">
            {profile.githubUrl && <a href={profile.githubUrl} className="inline-flex items-center gap-1 underline" rel="noreferrer" target="_blank" id="profile-github-link">GitHub <ExternalLink className="w-3 h-3" /></a>}
            {profile.linkedInUrl && <a href={profile.linkedInUrl} className="inline-flex items-center gap-1 underline" rel="noreferrer" target="_blank" id="profile-linkedin-link">LinkedIn <ExternalLink className="w-3 h-3" /></a>}
          </div>
        </div>
        <div className="flex gap-3">
          <div className="text-center px-4" id="profile-points"><Trophy className="w-4 h-4 mx-auto text-accent" /><div className="text-xl font-extrabold font-mono" data-testid="value">{profile.points}</div><div className="text-[11px] text-zinc-500">XP</div></div>
          <div className="text-center px-4" id="profile-ranking"><ListChecks className="w-4 h-4 mx-auto text-accent" /><div className="text-xl font-extrabold font-mono" data-testid="value">#{profile.ranking}</div><div className="text-[11px] text-zinc-500">Rank</div></div>
        </div>
      </header>

      <section className="grid grid-cols-2 lg:grid-cols-4 gap-3 lg:gap-4" id="profile-stats">
        <Card id="stat-solved" label="Solved" value={d.problemStats.totalSolved} hint={`E ${d.problemStats.easySolved} · M ${d.problemStats.mediumSolved} · H ${d.problemStats.hardSolved}`} />
        <Card id="stat-submissions" label="Submissions" value={d.submissionStats.totalSubmissions} hint={`${d.submissionStats.acceptedSubmissions} accepted`} />
        <Card id="stat-acceptance" label="Acceptance" value={`${d.submissionStats.acceptanceRate}%`} />
        <Card id="stat-streak" label="Streak" value={d.streak.currentStreak} hint={`best ${d.streak.maxStreak}`} />
      </section>

      <section className="surface p-5" id="profile-activity">
        <h2 className="text-base font-extrabold tracking-tight mb-3 inline-flex items-center gap-2"><Flame className="w-4 h-4 text-accent" /> Activity</h2>
        <div className="flex gap-1 overflow-x-auto">
          {weeks(d.activityMap).map((col, i) => (
            <div key={i} className="flex flex-col gap-1">
              {col.map((day) => (
                <div key={day.date} id={`activity-${day.date}`} data-count={day.count} title={`${day.date}: ${day.count} submissions`} className={`w-3.5 h-3.5 rounded-sm ${shade(day.count)}`} />
              ))}
            </div>
          ))}
        </div>
      </section>

      <div className="grid grid-cols-1 xl:grid-cols-[1.4fr_1fr] gap-6">
        <section className="surface overflow-hidden" id="profile-recent">
          <div className="flex items-center justify-between px-5 py-3 border-b border-zinc-800">
            <h2 className="text-base font-extrabold tracking-tight">Recent submissions</h2>
            <Link href="/submissions" id="profile-all-submissions" className="text-xs underline text-zinc-300">See all</Link>
          </div>
          {d.recentSubmissions.length === 0 ? (
            <p className="p-6 text-sm text-zinc-500" id="profile-recent-empty">
              Nothing submitted yet. <Link href="/problems" className="underline text-zinc-200">Pick a problem</Link>.
            </p>
          ) : (
            <ul className="divide-y divide-zinc-800">
              {d.recentSubmissions.map((s) => (
                <li key={s.id} className="flex items-center gap-3 px-5 py-3 text-sm" data-status={s.status}>
                  <Link href={`/problems/${s.problemSlug}`} className="font-semibold hover:underline flex-1 min-w-0 truncate">{s.problemTitle}</Link>
                  <span className={`px-2 py-0.5 rounded-full text-[11px] font-bold border ${getDiffColor(s.difficulty)}`}>{s.difficulty}</span>
                  <span className={s.status === "Accepted" ? "text-emerald-400 font-semibold" : "text-rose-400 font-semibold"}>{s.status}</span>
                  <span className="text-xs text-zinc-500 font-mono">{s.language}</span>
                </li>
              ))}
            </ul>
          )}
        </section>
        <ProfileForm profile={profile} />
      </div>
    </div>
  );
}
