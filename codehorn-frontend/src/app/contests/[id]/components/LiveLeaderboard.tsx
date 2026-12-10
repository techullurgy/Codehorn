"use client";

import { getLeaderboard } from "@/src/actions/contests";
import { formatDuration } from "@/src/libs/format";
import { ContestStatus, Leaderboard } from "@/src/types/Contest";
import { useQuery } from "@tanstack/react-query";
import { Radio } from "lucide-react";

/** The standings. While the contest is live it refreshes every few seconds. */
export const LiveLeaderboard = ({
  contestId, status, initial, slugs, titles, meId,
}: {
  contestId: string; status: ContestStatus; initial: Leaderboard | null; slugs: string[]; titles: Record<string, string>; meId: string | null;
}) => {
  const live = status === "LIVE";
  const { data } = useQuery({
    queryKey: ["leaderboard", contestId],
    queryFn: () => getLeaderboard(contestId),
    initialData: initial,
    refetchInterval: live ? 3000 : false,
  });
  const entries = data?.entries ?? [];

  return (
    <section className="surface overflow-hidden" id="leaderboard">
      <div className="flex items-center justify-between px-5 py-3 border-b border-zinc-800">
        <h2 className="text-base font-extrabold tracking-tight">Leaderboard</h2>
        <span className="text-xs text-zinc-500 inline-flex items-center gap-1.5">
          {live && <Radio className="w-3.5 h-3.5 text-emerald-400 animate-pulse" aria-hidden />}
          <span id="leaderboard-count">{data?.totalParticipants ?? 0} ranked</span>
          {live && <span id="leaderboard-live">· live</span>}
        </span>
      </div>
      {entries.length === 0 ? (
        <p className="p-6 text-sm text-zinc-500" id="leaderboard-empty">
          {status === "REGISTRATION_OPEN" || status === "REGISTRATION_CLOSED" ? "The leaderboard fills once the contest starts." : "Nobody has submitted anything yet."}
        </p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-left">
            <thead className="text-[11px] uppercase tracking-wider text-zinc-500 bg-zinc-950/50">
              <tr>
                <th className="py-2.5 px-4 w-14">#</th>
                <th className="py-2.5 px-4">Participant</th>
                <th className="py-2.5 px-4 text-right">Score</th>
                <th className="py-2.5 px-4 text-right">Time</th>
                {slugs.map((s) => (
                  <th key={s} className="py-2.5 px-4 text-center" title={titles[s] ?? s}>
                    {titles[s] ?? s}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-zinc-800">
              {entries.map((e) => (
                <tr key={e.userId} id={`leaderboard-row-${e.userId}`} className={e.userId === meId ? "bg-brand/10" : ""}>
                  <td className="py-2.5 px-4 font-mono font-bold" data-testid="rank">{e.rank}</td>
                  <td className="py-2.5 px-4 font-semibold">
                    {e.displayName}
                    {e.userId === meId && <span className="ml-2 text-[10px] font-bold text-accent">you</span>}
                  </td>
                  <td className="py-2.5 px-4 text-right font-mono font-bold" data-testid="score">{e.score}</td>
                  <td className="py-2.5 px-4 text-right font-mono text-zinc-400">{formatDuration(e.penaltySeconds)}</td>
                  {slugs.map((s) => {
                    const p = e.problems[s];
                    return (
                      <td key={s} className="py-2.5 px-4 text-center font-mono text-xs" data-slug={s}>
                        {p?.solved ? (
                          <span className="text-emerald-400">
                            ✓ {formatDuration(p.solvedAfterSeconds ?? 0)}
                            {p.wrongAttempts > 0 && <span className="text-rose-400"> (-{p.wrongAttempts})</span>}
                          </span>
                        ) : p && p.wrongAttempts > 0 ? (
                          <span className="text-rose-400">-{p.wrongAttempts}</span>
                        ) : (
                          <span className="text-zinc-700">–</span>
                        )}
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
};
