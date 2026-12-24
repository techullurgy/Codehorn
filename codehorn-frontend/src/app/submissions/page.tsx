import { getMySubmissions } from "@/src/actions/profile";
import { getSession } from "@/src/actions/auth";
import { backend } from "@/src/libs/backend";
import { ApiProblem } from "@/src/libs/adapters";
import { formatDateTime } from "@/src/libs/format";
import Link from "next/link";
import { redirect } from "next/navigation";

export const dynamic = "force-dynamic";

const VERDICT: Record<string, string> = {
  ACCEPTED: "Accepted", WRONG_ANSWER: "Wrong Answer", COMPILE_ERROR: "Compilation Error", RUNTIME_ERROR: "Runtime Error",
  TIME_LIMIT_EXCEEDED: "Time Limit Exceeded", MEMORY_LIMIT_EXCEEDED: "Memory Limit Exceeded", INTERNAL_ERROR: "Judging failed",
};
const KIND: Record<string, string> = { NORMAL: "Practice", DAILY_CHALLENGE: "Daily challenge", CONTEST: "Contest", PAST_CONTEST: "Past contest" };

export default async function SubmissionsPage() {
  if (!(await getSession())) redirect("/login");
  const [submissions, problems] = await Promise.all([
    getMySubmissions(),
    backend<ApiProblem[]>("/api/problems", { auth: false }).catch(() => [] as ApiProblem[]),
  ]);
  const titles = new Map(problems.map((p) => [p.slug, p.title]));

  return (
    <div className="flex-1 bg-zinc-950 text-zinc-100 flex flex-col px-4 md:px-6 py-5 md:py-6" id="submissions-page">
      <header className="mb-5">
        <h1 className="text-2xl md:text-3xl font-extrabold tracking-tight">
          My submissions<span className="inline-block w-2 h-2 rounded-full bg-brand ml-1.5 align-baseline" />
        </h1>
        <p className="text-sm text-zinc-500 mt-1">Everything you sent to the judge, newest first.</p>
      </header>

      <div className="surface overflow-hidden">
        {submissions.length === 0 ? (
          <p className="p-8 text-center text-zinc-400" id="submissions-empty">
            No submissions yet. <Link href="/problems" className="underline text-zinc-100">Pick a problem</Link>.
          </p>
        ) : (
          <div className="overflow-x-auto"><table className="w-full text-sm text-left">
            <thead className="text-[11px] uppercase tracking-wider text-zinc-500 bg-zinc-950/50">
              <tr>
                <th className="py-2.5 px-3 md:px-5">Problem</th>
                <th className="py-2.5 px-4">Result</th>
                <th className="py-2.5 px-4">For</th>
                <th className="hidden sm:table-cell py-2.5 px-4">Language</th>
                <th className="py-2.5 px-4">When</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-zinc-800">
              {submissions.map((s) => {
                const result = s.status === "JUDGED" ? VERDICT[s.verdict ?? ""] ?? s.verdict ?? "" : s.status === "QUEUED" ? "Queued" : "Judging…";
                return (
                  <tr key={s.id} id={`submission-row-${s.id}`} data-kind={s.kind} data-verdict={s.verdict ?? s.status}>
                    <td className="py-3 px-3 md:px-5 font-semibold">
                      <Link href={`/problems/${s.problemSlug}`} className="hover:underline">{titles.get(s.problemSlug) ?? s.problemSlug}</Link>
                    </td>
                    <td className={`py-3 px-4 font-semibold ${s.verdict === "ACCEPTED" ? "text-emerald-400" : s.status === "JUDGED" ? "text-rose-400" : "text-zinc-400"}`}>{result}</td>
                    <td className="py-3 px-4 text-xs">
                      {s.contestId ? <Link href={`/contests/${s.contestId}`} className="underline">{KIND[s.kind]}</Link> : KIND[s.kind]}
                    </td>
                    <td className="hidden sm:table-cell py-3 px-4 font-mono text-xs text-zinc-400">{s.language.toLowerCase()}</td>
                    <td className="py-3 px-3 md:px-4 font-mono text-xs text-zinc-500 whitespace-nowrap">{formatDateTime(s.submittedAt)}</td>
                  </tr>
                );
              })}
            </tbody>
          </table></div>
        )}
      </div>
    </div>
  );
}
