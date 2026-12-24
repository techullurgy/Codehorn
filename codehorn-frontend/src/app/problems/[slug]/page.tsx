import { getTodaysChallenge } from "@/src/actions/daily-challenge";
import { getProblemBySlug } from "@/src/actions/get-problem-by-slug";
import { ProblemPlaygroundContextProvider } from "@/src/contexts/problem-playground-context";
import { getQueryClient } from "@/src/libs/get-query-client";
import { Problem } from "@/src/types/Problem";
import { dehydrate, HydrationBoundary, noop } from "@tanstack/react-query";
import { notFound } from "next/navigation";
import LeftPanel from "./components/LeftPanel";
import SubmissionsContent from "./components/SubmissionsContent";
import EditorialContent from "./components/EditorialContent";
import DescriptionContent from "./components/DescriptionContent";
import PlaygroundContent from "./components/PlaygroundContent";
import ResizablePanel from "../../components/ResizablePanel";

type ProblemPlaygroundPageProps = {
  params: Promise<{ slug: string }>;
  searchParams: Promise<{ contest?: string }>;
};

// ProblemPlaygrondPage
export default async ({ params, searchParams }: ProblemPlaygroundPageProps) => {
  const slug = (await params).slug;
  const contestId = (await searchParams).contest ?? null;

  const queryClient = getQueryClient();

  const problem = await queryClient
    .fetchQuery<Problem>({
      queryKey: ["problem", slug],
      queryFn: () => getProblemBySlug(slug),
    })
    .catch(noop);

  if (!problem) {
    notFound();
  }

  const daily = await getTodaysChallenge();

  const LeftPanelElement = (
    <LeftPanel
      descriptionElement={
        <DescriptionContent isDailyChallenge={daily?.problemSlug === slug} contestId={contestId} problem={problem} />
      }
      editorialElement={<EditorialContent editorial={problem.editorial} />}
      submissionsElement={<SubmissionsContent />}
    />
  );

  const RightPanelElement = <PlaygroundContent />;

  return (
    <>
      <HydrationBoundary state={dehydrate(queryClient)}>
        <ProblemPlaygroundContextProvider
          slug={slug}
          testcases={problem.testcases}
          inputNames={problem.inputNames}
          starterCode={problem.starterCode}
          contestId={contestId}
        >
          <div
            className="flex-1 min-h-0 bg-zinc-950 overflow-hidden"
            id="workspace-splits-panel"
          >
            <ResizablePanel
              direction="horizontal"
              stackOnMobile
              initialSplit={40}
              minSize={25}
              maxSize={75}
              idPrefix="workspace-split"
              left={LeftPanelElement}
              right={RightPanelElement}
            />
          </div>
        </ProblemPlaygroundContextProvider>
      </HydrationBoundary>
    </>
  );
};
