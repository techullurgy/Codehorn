import { getTodaysChallenge } from "@/src/actions/daily-challenge";
import { getDailyStats } from "@/src/actions/profile";
import { getSession } from "@/src/actions/auth";
import { Countdown } from "@/src/app/components/Countdown";
import { getDiffColor } from "@/src/app/utils/get-diff-color";
import { DailyChallengeCalendar } from "@/src/app/problems/components/DailyChallengeCalendar";
import { backend } from "@/src/libs/backend";
import { ApiProblem } from "@/src/libs/adapters";
import { CalendarCheck, Flame, Medal, Star } from "lucide-react";
import Link from "next/link";

export const dynamic = "force-dynamic";

const Stat = ({ id, label, value, Icon }: { id: string; label: string; value: number | string; Icon: typeof Flame }) => (
  <div className="surface p-4 flex items-center gap-3" id={id}>
    <Icon className="w-5 h-5 text-accent shrink-0" aria-hidden />
    <div>
      <div className="text-xl font-extrabold font-mono leading-none" data-testid="value">{value}</div>
      <div className="text-[11px] uppercase tracking-wider text-zinc-500 mt-1">{label}</div>
    </div>
  </div>
);

export default async function DailyPage() {
  const [today, stats, session, problems] = await Promise.all([
    getTodaysChallenge(),
    getDailyStats(),
    getSession(),
    backend<ApiProblem[]>("/api/problems", { auth: false }).catch(() => [] as ApiProblem[]),
  ]);
  const problem = today ? problems.find((p) => p.slug === today.problemSlug) : undefined;
  const resetsAt = today?.secondsUntilReset != null ? new Date(Date.now() + today.secondsUntilReset * 1000).toISOString() : null;

  return (
    <div className="flex-1 bg-zinc-950 text-zinc-100 flex flex-col px-4 md:px-6 py-5 md:py-6 gap-6" id="daily-page">
      <header>
        <h1 className="text-2xl md:text-3xl font-extrabold tracking-tight inline-flex items-center gap-2">
          <CalendarCheck className="w-6 h-6 text-accent" />
          Daily challenge
          <span className="inline-block w-2 h-2 rounded-full bg-brand ml-0.5 align-baseline" />
        </h1>
        <p className="text-sm text-zinc-500 mt-1">One problem a day (UTC). Solve it on its day for bonus points and to keep your streak.</p>
      </header>

      {today && problem ? (
        <section className="surface brand-glow p-5 md:p-6 flex flex-col md:flex-row md:items-center md:justify-between gap-5" id="daily-today-card" data-completed={String(today.completed)}>
          <div className="flex flex-col gap-2">
            <div className="text-xs text-zinc-500 font-mono" id="daily-date">{today.date}</div>
            <h2 className="text-xl font-extrabold tracking-tight" id="daily-title">{problem.title}</h2>
            <div className="flex items-center gap-2 text-xs">
              <span className={`px-2.5 py-0.5 rounded-full font-bold border ${getDiffColor(problem.difficulty)}`}>{problem.difficulty}</span>
              <span className="text-zinc-500">{problem.category}</span>
              <span className="text-zinc-500">· 10 points</span>
            </div>
            <div className="text-sm mt-1" id="daily-state">
              {today.completed === true ? (
                <span className="text-emerald-400 font-semibold">Solved today ✓</span>
              ) : today.completed === false ? (
                <span className="text-zinc-300">Not solved yet</span>
              ) : (
                <span className="text-zinc-400">
                  <Link href="/login" className="underline text-zinc-100">Log in</Link> to track your progress
                </span>
              )}
            </div>
          </div>
          <div className="flex flex-col items-start md:items-end gap-3">
            {resetsAt && (
              <div className="text-xs text-zinc-500">
                New challenge in <span className="text-zinc-100 text-sm" id="daily-reset"><Countdown target={resetsAt} serverNow={new Date().toISOString()} /></span>
              </div>
            )}
            <Link href={`/problems/${problem.slug}`} id="daily-solve" className="btn-brand text-sm px-5 py-2 rounded-lg">
              {today.completed ? "Review it" : "Solve today's challenge"}
            </Link>
          </div>
        </section>
      ) : (
        <section className="surface p-8 text-center text-zinc-400" id="daily-none">
          There is no daily challenge today.
        </section>
      )}

      {session ? (
        stats && (
          <section className="grid grid-cols-2 lg:grid-cols-4 gap-3 lg:gap-4" id="daily-stats">
            <Stat id="daily-stat-streak" label="Current streak" value={stats.currentStreak} Icon={Flame} />
            <Stat id="daily-stat-longest" label="Longest streak" value={stats.longestStreak} Icon={Medal} />
            <Stat id="daily-stat-completed" label="Completed" value={stats.totalCompleted} Icon={CalendarCheck} />
            <Stat id="daily-stat-points" label="Points earned" value={stats.totalPoints} Icon={Star} />
          </section>
        )
      ) : (
        <p className="text-sm text-zinc-500" id="daily-login-hint">Log in to see your streak and completed days.</p>
      )}

      <DailyChallengeCalendar />
    </div>
  );
}
