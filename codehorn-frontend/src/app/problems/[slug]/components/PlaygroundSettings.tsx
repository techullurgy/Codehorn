import { useProblemPlaygroundStore } from "@/src/store/hooks/use-problem-playground-store";
import { Problem } from "@/src/types/Problem";
import { useQueryClient } from "@tanstack/react-query";
import { Check, Copy, RotateCcw } from "lucide-react";
import { useState } from "react";
import { CodeLanguageSelector } from "./CodeLanguageSelector";

export const PlaygroundSettings = () => {
  const slug = useProblemPlaygroundStore((s) => s.slug);
  const language = useProblemPlaygroundStore((s) => s.selectedCodeLanguage);
  const code = useProblemPlaygroundStore((s) => s.codeDraft);
  const updateCodeDraft = useProblemPlaygroundStore((s) => s.updateCodeDraft);
  const queryClient = useQueryClient();

  const [copied, setCopied] = useState(false);

  const handleResetDraft = () => {
    const starter = queryClient.getQueryData<Problem>(["problem", slug])?.starterCode[language] ?? "";
    updateCodeDraft(starter);
  };
  const handleCopyCode = async () => {
    await navigator.clipboard.writeText(code ?? "");
    setCopied(true);
    setTimeout(() => setCopied(false), 1500);
  };

  const iconButton =
    "h-8 w-8 flex items-center justify-center rounded-lg border border-zinc-800 bg-zinc-900 text-zinc-400 hover:text-zinc-100 hover:border-zinc-600 transition-all";

  return (
    <div className="px-4 h-12 flex items-center justify-between border-b border-zinc-800 bg-zinc-950 shrink-0 select-none">
      <CodeLanguageSelector />

      <div className="flex items-center space-x-2">
        <button id="editor-copy-btn" onClick={handleCopyCode} className={iconButton} title="Copy code">
          {copied ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Copy className="w-3.5 h-3.5" />}
        </button>
        <button id="editor-reset-btn" onClick={handleResetDraft} className={iconButton} title="Reset to starter code">
          <RotateCcw className="w-3.5 h-3.5" />
        </button>
      </div>
    </div>
  );
};
