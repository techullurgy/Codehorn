"use client";

import { getDiffColor } from "@/src/app/utils/get-diff-color";
import { Problem } from "@/src/types/Problem";
import { BookOpen, CheckCircle2, ChevronRight, CircleDashed } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";

const StatusIcon = ({ status }: { status: Problem["status"] }) =>
  status === "Solved" ? (
    <CheckCircle2 className="w-4 h-4 text-emerald-500" aria-label="Solved" />
  ) : status === "Attempted" ? (
    <CircleDashed className="w-4 h-4 text-amber-500" aria-label="Attempted" />
  ) : (
    <span className="w-4 h-4" aria-label="Todo" />
  );

export const ProblemsTable = ({ problems }: { problems: Problem[] }) => {
  const router = useRouter();
  return (
  <div className="surface overflow-x-auto custom-minimal-scrollbar">
    <div className="min-w-full">
      <table className="w-full text-left border-collapse" id="problems-table">
        <thead>
          <tr className="border-b border-zinc-800 text-zinc-500 text-[10px] tracking-wider font-bold uppercase select-none bg-zinc-950/20">
            <th className="py-3.5 px-3 md:px-5 w-12 md:w-16 text-center">Status</th>
            <th className="py-3.5 px-4">Title</th>
            <th className="py-3.5 px-4 w-32">Difficulty</th>
            <th className="hidden md:table-cell py-3.5 px-4 w-40">Acceptance Rate</th>
            <th className="hidden lg:table-cell py-3.5 px-4 w-44">Category</th>
            <th className="py-3.5 px-3 md:px-5 w-24 text-center">Action</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-zinc-800/45">
          {problems.length > 0 ? (
            problems.map((problem) => (
              <tr
                key={problem.id}
                id={`problems-row-${problem.slug}`}
                onClick={() => router.push(`/problems/${problem.slug}`)}
                className="hover:bg-zinc-850/60 group cursor-pointer transition-colors duration-150 text-sm [&>td:first-child]:border-l-2 [&>td:first-child]:border-transparent hover:[&>td:first-child]:border-brand"
              >
                {/* Status checklist icon */}
                <td
                  className="py-4 px-3 md:px-5 text-center"
                  onClick={(e) => e.stopPropagation()}
                >
                  <div className="flex justify-center items-center">
                    <StatusIcon status={problem.status} />
                  </div>
                </td>

                {/* Title and custom slug identifier */}
                <td className="py-4 px-4 font-medium text-zinc-200 group-hover:text-zinc-100 transition-colors duration-150">
                  <div className="flex items-center space-x-2.5">
                    <span>
                      {problem.id}. {problem.title}
                    </span>
                  </div>
                </td>

                {/* Difficulty labels */}
                <td className="py-4 px-2 md:px-4">
                  <span
                    className={`px-2.5 py-0.5 rounded-full text-xs font-bold border ${getDiffColor(problem.difficulty)}`}
                  >
                    {problem.difficulty}
                  </span>
                </td>

                {/* Acceptance Rate with custom styled bar */}
                <td className="hidden md:table-cell py-4 px-4 text-zinc-400 font-mono text-xs">
                  <div className="flex items-center space-x-2">
                    <span className="w-10 text-right">
                      {problem.acceptanceRate}%
                    </span>
                    <div className="flex-1 max-w-24 bg-zinc-950 h-1 rounded-full overflow-hidden border border-zinc-850">
                      <div
                        className="bg-brand h-1"
                        style={{ width: `${problem.acceptanceRate}%` }}
                      />
                    </div>
                  </div>
                </td>

                {/* Topic tag tags */}
                <td className="hidden lg:table-cell py-4 px-4 text-zinc-400 text-xs">
                  <span className="bg-zinc-950 px-2 py-1 rounded border border-zinc-850 font-normal">
                    {problem.category.join(" / ")}
                  </span>
                </td>

                {/* Immediate compiler links */}
                <td className="py-4 px-3 md:px-5 text-center">
                  <Link
                    href={`/problems/${problem.slug}`}
                    id={`solve-btn-${problem.slug}`}
                    onClick={(e) => e.stopPropagation()}
                    className="inline-flex items-center space-x-1 text-zinc-300 group-hover:bg-brand group-hover:text-brand-ink group-hover:border-brand border border-zinc-800 px-3 py-1 rounded-lg text-xs font-semibold transition-all duration-150"
                  >
                    <span>Code</span>
                    <ChevronRight className="w-3.5 h-3.5 text-zinc-500" />
                  </Link>
                </td>
              </tr>
            ))
          ) : (
            <tr>
              <td
                colSpan={6}
                className="py-12 text-center text-zinc-500 font-medium"
              >
                <div className="flex flex-col items-center justify-center space-y-2">
                  <BookOpen className="w-8 h-8 text-zinc-700 animate-pulse" />
                  <p className="text-zinc-400">
                    No problems found matching active queries.
                  </p>
                  <Link
                    href="/problems"
                    className="text-xs text-zinc-300 underline hover:text-zinc-100"
                  >
                    Clear filters and try again
                  </Link>
                </div>
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  </div>
);
};
