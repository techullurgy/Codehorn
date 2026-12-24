import { getBackendNow, getContest, getLeaderboard } from "@/src/actions/contests";
import { getSession } from "@/src/actions/auth";
import { backend } from "@/src/libs/backend";
import { ApiProblem } from "@/src/libs/adapters";
import { Countdown } from "@/src/app/components/Countdown";
import { StatusBadge } from "@/src/app/components/StatusBadge";
import { getDiffColor } from "@/src/app/utils/get-diff-color";
import { formatDateTime, humanMinutes } from "@/src/libs/format";
import { ArrowLeft, ChevronRight } from "lucide-react";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ContestActions } from "./components/ContestActions";
import { LiveLeaderboard } from "./components/LiveLeaderboard";

export const dynamic = "force-dynamic";

export default async function ContestPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const contest = await getContest(id);
  if (!contest) notFound();

  const [session, leaderboard, now, problems] = await Promise.all([
    getSession(),
    getLeaderboard(id),
    getBackendNow(id),
    backend<ApiProblem[]>("/api/problems", { auth: false }).catch(() => [] as ApiProblem[]),
  ]);
  const bySlug = new Map(problems.map((p) => [p.slug, p]));
  const titles = Object.fromEntries(contest.problems.map((p) => [p.problemSlug, bySlug.get(p.problemSlug)?.title ?? p.problemSlug]));
  const totalPoints = contest.problems.reduce((a, p) => a + p.points, 0);

  return (
    <div className="flex-1 bg-zinc-950 text-zinc-100 flex flex-col px-4 md:px-6 py-5 md:py-6 gap-6" id="contest-page" data-status={contest.status}>
      <Link href="/contests" className="text-xs text-zinc-500 hover:text-zinc-200 inline-flex items-center gap-1 w-fit" id="contest-back">
        <ArrowLeft className="w-3.5 h-3.5" /> All contests
      </Link>

      <header className="surface brand-glow p-5 md:p-6 flex flex-col lg:flex-row lg:items-start lg:justify-between gap-5">
        <div className="flex flex-col gap-3 max-w-3xl">
          <div className="flex items-center gap-3 flex-wrap">
            <h1 className="text-2xl md:text-3xl font-extrabold tracking-tight" id="contest-title">{contest.title}</h1>
            <StatusBadge status={contest.status} id="contest-status" />
          </div>
          {contest.description && <p className="text-sm text-zinc-400" id="contest-description">{contest.description}</p>}
          <dl className="grid grid-cols-2 sm:grid-cols-4 gap-x-6 gap-y-2 text-xs">
            <div><dt className="text-zinc-500">Starts</dt><dd className="font-mono text-zinc-200" id="contest-start">{formatDateTime(contest.startTime)}</dd></div>
            <div><dt className="text-zinc-500">Length</dt><dd className="font-mono text-zinc-200">{humanMinutes(contest.durationMinutes)}</dd></div>
            <div><dt className="text-zinc-500">Registration closes</dt><dd className="font-mono text-zinc-200">{formatDateTime(contest.registrationClosesAt)}</dd></div>
            <div><dt className="text-zinc-500">Registered</dt><dd className="font-mono text-zinc-200" id="contest-registered">{contest.registeredCount}{contest.status === "LIVE" ? ` · ${contest.attendingCount} attending` : ""}</dd></div>
          </dl>
          <ContestActions contest={contest} loggedIn={!!session} />
        </div>

        <div className="surface p-4 min-w-52 text-center shrink-0">
          {contest.status === "REGISTRATION_OPEN" || contest.status === "REGISTRATION_CLOSED" ? (
            <>
              <div className="text-[11px] uppercase tracking-wider text-zinc-500">Starts in</div>
              <div className="text-3xl font-extrabold mt-1" id="contest-countdown"><Countdown target={contest.startTime} serverNow={now} /></div>
            </>
          ) : contest.status === "LIVE" ? (
            <>
              <div className="text-[11px] uppercase tracking-wider text-emerald-400">Ends in</div>
              <div className="text-3xl font-extrabold mt-1" id="contest-countdown"><Countdown target={contest.endTime} serverNow={now} /></div>
            </>
          ) : (
            <div className="text-sm text-zinc-400" id="contest-countdown">{contest.status === "ENDED" ? "Finished" : "Cancelled"}</div>
          )}
        </div>
      </header>

      <section className="surface overflow-hidden" id="contest-problems">
        <div className="flex items-center justify-between px-4 md:px-5 py-3 border-b border-zinc-800">
          <h2 className="text-base font-extrabold tracking-tight">Problems</h2>
          <span className="text-xs text-zinc-500">{contest.problemCount} problems{contest.problems.length > 0 ? ` · ${totalPoints} points` : ""}</span>
        </div>
        {contest.problems.length === 0 ? (
          <p className="p-6 text-sm text-zinc-500" id="contest-problems-hidden">
            {contest.status === "CANCELLED" ? "This contest was cancelled." : "The problems are revealed when the contest starts."}
          </p>
        ) : (
          <div className="overflow-x-auto"><table className="w-full text-sm text-left">
            <tbody className="divide-y divide-zinc-800">
              {contest.problems.map((p) => {
                const full = bySlug.get(p.problemSlug);
                return (
                  <tr key={p.problemSlug} id={`contest-problem-${p.problemSlug}`}>
                    <td className="py-3 px-3 md:px-5 w-10 font-mono text-zinc-500">{p.order}</td>
                    <td className="py-3 px-2 font-semibold">{full?.title ?? p.problemSlug}</td>
                    <td className="py-3 px-2 whitespace-nowrap">
                      {full && <span className={`px-2.5 py-0.5 rounded-full text-xs font-bold border ${getDiffColor(full.difficulty)}`}>{full.difficulty}</span>}
                    </td>
                    <td className="py-3 px-2 font-mono text-xs text-zinc-400 whitespace-nowrap">{p.points} pts</td>
                    <td className="py-3 px-3 md:px-5 text-right whitespace-nowrap">
                      <Link
                        href={`/problems/${p.problemSlug}?contest=${contest.id}`}
                        id={`contest-solve-${p.problemSlug}`}
                        className="inline-flex items-center gap-1 text-xs font-semibold border border-zinc-800 hover:bg-brand hover:text-brand-ink hover:border-brand rounded-lg px-3 py-1 transition-colors"
                      >
                        {contest.status === "ENDED" ? "Practice" : "Solve"} <ChevronRight className="w-3.5 h-3.5" />
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table></div>
        )}
      </section>

      <LiveLeaderboard
        contestId={contest.id}
        status={contest.status}
        initial={leaderboard}
        slugs={contest.problems.map((p) => p.problemSlug)}
        titles={titles}
        meId={session?.id ?? null}
      />
    </div>
  );
}
