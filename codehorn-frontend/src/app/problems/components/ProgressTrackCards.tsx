type ProgressTrackCardsProps = {
  solvedTotal: number;
  totalProblems: number;
  totalEasy: number;
  totalMedium: number;
  totalHard: number;
  easySolvedCount: number;
  mediumSolvedCount: number;
  hardSolvedCount: number;
};

const Ring = ({ percent }: { percent: number }) => {
  const r = 34;
  const c = 2 * Math.PI * r;
  return (
    <svg viewBox="0 0 80 80" className="w-20 h-20 -rotate-90 shrink-0" aria-hidden>
      <circle cx="40" cy="40" r={r} fill="none" strokeWidth="8" className="stroke-zinc-800" />
      <circle
        cx="40" cy="40" r={r} fill="none" strokeWidth="8" strokeLinecap="round"
        className="stroke-brand transition-all duration-700"
        strokeDasharray={c}
        strokeDashoffset={c * (1 - Math.min(100, percent) / 100)}
      />
    </svg>
  );
};

const Level = ({
  label, solved, total, bar, text, id,
}: { label: string; solved: number; total: number; bar: string; text: string; id: string }) => (
  <div className="surface p-4 flex flex-col justify-between gap-3" id={id}>
    <div className="flex items-center justify-between">
      <span className={`text-[11px] font-bold uppercase tracking-wider ${text}`}>{label}</span>
      <span className="text-xs font-mono text-zinc-500">
        <span className="text-zinc-100 font-bold text-base">{solved}</span>/{total}
      </span>
    </div>
    <div className="h-1.5 rounded-full bg-zinc-800 overflow-hidden">
      <div
        className={`h-full rounded-full ${bar} transition-all duration-700`}
        style={{ width: `${total ? (solved / total) * 100 : 0}%` }}
      />
    </div>
  </div>
);

export const ProgressTrackCards = ({
  solvedTotal, totalProblems, totalEasy, totalMedium, totalHard,
  easySolvedCount, mediumSolvedCount, hardSolvedCount,
}: ProgressTrackCardsProps) => {
  const completion = totalProblems ? Math.round((solvedTotal / totalProblems) * 100) : 0;
  return (
    <div className="grid grid-cols-1 sm:grid-cols-3 lg:grid-cols-[1.4fr_1fr_1fr_1fr] gap-3 lg:gap-4 mb-5">
      <div className="surface brand-glow p-5 flex items-center gap-5 sm:col-span-3 lg:col-span-1" id="progress-total">
        <div className="relative">
          <Ring percent={completion} />
          <span className="absolute inset-0 flex items-center justify-center text-sm font-extrabold text-zinc-100">
            {completion}%
          </span>
        </div>
        <div>
          <span className="text-zinc-500 text-[11px] uppercase tracking-wider font-bold block">
            Your progress
          </span>
          <div className="flex items-baseline gap-2 mt-0.5">
            <span className="text-4xl font-extrabold tracking-tight text-zinc-100">{solvedTotal}</span>
            <span className="text-zinc-500 text-sm">/ {totalProblems} solved</span>
          </div>
        </div>
      </div>
      <Level id="progress-easy" label="Easy" solved={easySolvedCount} total={totalEasy} bar="bg-emerald-500" text="text-emerald-500" />
      <Level id="progress-medium" label="Medium" solved={mediumSolvedCount} total={totalMedium} bar="bg-brand" text="text-accent" />
      <Level id="progress-hard" label="Hard" solved={hardSolvedCount} total={totalHard} bar="bg-rose-500" text="text-rose-500" />
    </div>
  );
};
