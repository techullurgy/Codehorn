import { ContestStatus } from "@/src/types/Contest";

const STYLES: Record<ContestStatus, { label: string; cls: string }> = {
  LIVE: { label: "Live", cls: "text-emerald-400 bg-emerald-500/10 border-emerald-500/30" },
  REGISTRATION_OPEN: { label: "Registration open", cls: "text-brand-ink bg-brand border-brand" },
  REGISTRATION_CLOSED: { label: "Registration closed", cls: "text-amber-400 bg-amber-500/10 border-amber-500/30" },
  ENDED: { label: "Ended", cls: "text-zinc-400 bg-zinc-800/60 border-zinc-700" },
  CANCELLED: { label: "Cancelled", cls: "text-rose-400 bg-rose-500/10 border-rose-500/30" },
};

export const StatusBadge = ({ status, id }: { status: ContestStatus; id?: string }) => (
  <span id={id} data-status={status} className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold border whitespace-nowrap ${STYLES[status].cls}`}>
    {STYLES[status].label}
  </span>
);
