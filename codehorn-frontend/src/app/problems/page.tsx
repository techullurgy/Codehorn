import { fetchCategories, fetchProblems } from "@/src/actions/fetch-problems";
import { fetchProblemTotals } from "@/src/actions/fetch-total-problems-count";
import { fetchUserDashboard } from "@/src/actions/fetch-user-dashboard";
import { DailyChallengeCalendar } from "./components/DailyChallengeCalendar";
import { FilterBox } from "./components/FilterBox";
import { Pagination } from "./components/Pagination";
import { ProblemsTable } from "./components/ProblemsTable";
import { ProgressTrackCards } from "./components/ProgressTrackCards";

type ProblemsPageProps = {
  searchParams: Promise<{
    page?: string;
    loadSize?: string;
    query?: string;
    difficulty?: string;
    status?: string;
    category?: string;
  }>;
};

// ProblemsPage
export default async ({ searchParams }: ProblemsPageProps) => {
  const { page, loadSize, query, difficulty, status, category } =
    await searchParams;

  const [listing, totals, dashboard, categories] = await Promise.all([
    fetchProblems({
      page: Number(page),
      loadSize: Number(loadSize),
      query,
      difficulty,
      status,
      category,
    }),
    fetchProblemTotals(),
    fetchUserDashboard(null),
    fetchCategories(),
  ]);

  return (
    <div
      className="flex-1 bg-zinc-950 text-zinc-100 flex flex-col px-4 md:px-6 py-5 md:py-6"
      id="problem-listing-panel"
    >
      <header className="mb-5 flex flex-col sm:flex-row sm:items-end sm:justify-between gap-2">
        <div>
          <h1 className="text-2xl md:text-3xl font-extrabold tracking-tight">
            Problems
            <span className="inline-block w-2 h-2 rounded-full bg-brand ml-1.5 align-baseline" />
          </h1>
          <p className="text-sm text-zinc-500 mt-1">
            Pick one, write it, run it, submit it.
          </p>
        </div>
      </header>

      <ProgressTrackCards
        solvedTotal={
          dashboard.easySolvedCount +
          dashboard.mediumSolvedCount +
          dashboard.hardSolvedCount
        }
        totalProblems={totals.total}
        totalEasy={totals.easy}
        totalMedium={totals.medium}
        totalHard={totals.hard}
        easySolvedCount={dashboard.easySolvedCount}
        mediumSolvedCount={dashboard.mediumSolvedCount}
        hardSolvedCount={dashboard.hardSolvedCount}
      />

      <DailyChallengeCalendar />

      <FilterBox
        categories={categories}
        filterCategory={category ?? "All"}
        status={status ?? "All"}
        difficulty={difficulty ?? "All"}
        query={query ?? ""}
      />

      <ProblemsTable problems={listing.problems} />

      <Pagination
        page={listing.page}
        pageCount={listing.pageCount}
        total={listing.total}
      />
    </div>
  );
};
