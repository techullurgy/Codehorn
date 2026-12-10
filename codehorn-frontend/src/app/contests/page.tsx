import { getBackendNow, listContests } from "@/src/actions/contests";
import { Countdown } from "@/src/app/components/Countdown";
import { StatusBadge } from "@/src/app/components/StatusBadge";
import { formatDateTime } from "@/src/libs/format";
import { ContestSummary } from "@/src/types/Contest";
import { Swords, Users } from "lucide-react";
import Link from "next/link";

export const dynamic = "force-dynamic";

const Card = ({ c, now }: { c: ContestSummary; now: string }) => {
  const durationMinutes = Math.round((new Date(c.endTime).getTime() - new Date(c.startTime).getTime()) / 60000);
  return (
    <Link
      href={`/contests/${c.id}`}
      id={`contest-card-${c.id}`}
      data-status={c.status}
      className="surface p-5 flex flex-col gap-3 hover:border-zinc-600 transition-colors"
    >
      <div className="flex items-start justify-between gap-3">
        <h3 className="text-base font-extrabold tracking-tight">{c.title}</h3>
        <StatusBadge status={c.status} />
      </div>
      <dl className="grid grid-cols-2 gap-x-4 gap-y-1 text-xs text-zinc-400">
        <dt className="text-zinc-500">Starts</dt>
        <dd className="font-mono text-zinc-200">{formatDateTime(c.startTime)}</dd>
        <dt className="text-zinc-500">Length</dt>
        <dd className="font-mono text-zinc-200">{durationMinutes} min</dd>
        <dt className="text-zinc-500">Problems</dt>
        <dd className="font-mono text-zinc-200">{c.problemCount}</dd>
      </dl>
      <div className="flex items-center justify-between text-xs text-zinc-500">
        <span className="inline-flex items-center gap-1.5">
          <Users className="w-3.5 h-3.5" />
          <span id={`contest-registered-${c.id}`}>{c.registeredCount} registered</span>
        </span>
        {c.status === "REGISTRATION_OPEN" || c.status === "REGISTRATION_CLOSED" ? (
          <span>
            starts in <Countdown target={c.startTime} serverNow={now} />
          </span>
        ) : c.status === "LIVE" ? (
          <span>
            ends in <Countdown target={c.endTime} serverNow={now} />
          </span>
        ) : null}
      </div>
    </Link>
  );
};

const Section = ({ id, title, hint, items, now }: { id: string; title: string; hint: string; items: ContestSummary[]; now: string }) => (
  <section className="mb-8" id={id}>
    <div className="flex items-baseline gap-3 mb-3">
      <h2 className="text-lg font-extrabold tracking-tight">{title}</h2>
      <span className="text-xs text-zinc-500">{items.length === 0 ? hint : `${items.length}`}</span>
    </div>
    {items.length > 0 && (
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-3 lg:gap-4">
        {items.map((c) => (
          <Card key={c.id} c={c} now={now} />
        ))}
      </div>
    )}
  </section>
);

export default async function ContestsPage() {
  const contests = await listContests();
  const now = await getBackendNow(contests[0]?.id);
  const live = contests.filter((c) => c.status === "LIVE");
  const upcoming = contests
    .filter((c) => c.status === "REGISTRATION_OPEN" || c.status === "REGISTRATION_CLOSED")
    .sort((a, b) => a.startTime.localeCompare(b.startTime));
  const past = contests.filter((c) => c.status === "ENDED");
  const cancelled = contests.filter((c) => c.status === "CANCELLED");

  return (
    <div className="flex-1 bg-zinc-950 text-zinc-100 flex flex-col px-4 md:px-6 py-5 md:py-6" id="contests-page">
      <header className="mb-6">
        <h1 className="text-2xl md:text-3xl font-extrabold tracking-tight inline-flex items-center gap-2">
          <Swords className="w-6 h-6 text-accent" />
          Contests
          <span className="inline-block w-2 h-2 rounded-full bg-brand ml-0.5 align-baseline" />
        </h1>
        <p className="text-sm text-zinc-500 mt-1">Register before it starts, solve against the clock, climb the leaderboard.</p>
      </header>

      {contests.length === 0 && (
        <div className="surface p-8 text-center text-zinc-400" id="contests-empty">
          No contests yet. Check back soon.
        </div>
      )}
      {contests.length > 0 && (
        <>
          <Section id="contests-live" title="Live now" hint="Nothing is running right now." items={live} now={now} />
          <Section id="contests-upcoming" title="Upcoming" hint="Nothing is scheduled." items={upcoming} now={now} />
          <Section id="contests-past" title="Past" hint="No contest has ended yet." items={past} now={now} />
          {cancelled.length > 0 && <Section id="contests-cancelled" title="Cancelled" hint="" items={cancelled} now={now} />}
        </>
      )}
    </div>
  );
}
