import { runUserCode as runUserCodeAction } from "@/src/actions/run-user-code";
import { useProblemPlaygroundStore } from "@/src/store/hooks/use-problem-playground-store";
import { RunOutcome } from "@/src/types/Submission";
import { useIsMutating, useMutation } from "@tanstack/react-query";
import { Play } from "lucide-react";

export const RunCodeButton = () => {
  const slug = useProblemPlaygroundStore((state) => state.slug);
  const testcases = useProblemPlaygroundStore((state) => state.testcases);
  const inputNames = useProblemPlaygroundStore((state) => state.inputNames);
  const language = useProblemPlaygroundStore(
    (state) => state.selectedCodeLanguage,
  );
  const code = useProblemPlaygroundStore((state) => state.codeDraft);
  const switchToConsoleTab = useProblemPlaygroundStore(
    (state) => state.switchToConsoleTab,
  );

  const { mutate: runUserCode, isPending: isRunning } = useMutation<RunOutcome>({
    mutationKey: ["problem", slug, "run-code"],
    mutationFn: async () => {
      const result = await runUserCodeAction({ slug, language, code: code ?? "", testcases, inputNames });
      if (result.ok === false) throw new Error(result.message);
      return result.value;
    },
    onMutate: () => {
      switchToConsoleTab("testresults");
    },
  });

  const isSubmitting =
    useIsMutating({
      mutationKey: ["problem", slug, "submit-code"],
      exact: true,
    }) > 0;

  return (
    <button
      id="codehorn-run-btn"
      onClick={() => runUserCode()}
      disabled={isRunning || isSubmitting}
      title="Run tests"
      className="h-10 w-10 sm:h-auto sm:w-auto px-0 sm:px-4 py-1.5 text-xs bg-zinc-850 hover:bg-zinc-800 text-zinc-100 border border-zinc-700 rounded-lg font-semibold transition-all flex items-center justify-center sm:space-x-1.5 disabled:opacity-40 disabled:cursor-not-allowed shrink-0"
    >
      {isRunning ? (
        <div className="w-4 h-4 sm:w-3.5 sm:h-3.5 rounded-full border border-current border-t-transparent animate-spin" />
      ) : (
        <Play className="w-4 h-4 sm:w-3 sm:h-3 text-accent fill-current" />
      )}
      <span className="hidden sm:inline">Run tests</span>
    </button>
  );
};
