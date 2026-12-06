"use client";

import { usePathname, useRouter, useSearchParams } from "next/navigation";

type PaginationProps = { page: number; pageCount: number; total: number };

export const Pagination = ({ page, pageCount, total }: PaginationProps) => {
  const router = useRouter();
  const pathname = usePathname();
  const current = useSearchParams();

  const go = (target: number) => {
    const next = new URLSearchParams(current.toString());
    if (target <= 1) next.delete("page");
    else next.set("page", String(target));
    router.push(`${pathname}${next.size ? `?${next}` : ""}`);
  };

  const button = "px-3 py-1 rounded border border-zinc-800 bg-zinc-900";
  return (
    <div className="flex justify-between items-center mt-6 text-xs text-zinc-500 px-2 font-medium">
      <span id="problems-total">{total} problems</span>
      <div className="flex space-x-1 items-center">
        <button
          id="pagination-prev"
          className={`${button} disabled:cursor-not-allowed disabled:opacity-50`}
          disabled={page <= 1}
          onClick={() => go(page - 1)}
        >
          Prev
        </button>
        <span className="px-3 py-1.5 rounded border border-zinc-700 bg-zinc-900 text-zinc-100">
          {page} / {pageCount}
        </span>
        <button
          id="pagination-next"
          className={`${button} disabled:cursor-not-allowed disabled:opacity-50`}
          disabled={page >= pageCount}
          onClick={() => go(page + 1)}
        >
          Next
        </button>
      </div>
    </div>
  );
};
