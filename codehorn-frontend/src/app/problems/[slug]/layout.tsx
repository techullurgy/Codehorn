import { PropsWithChildren } from "react";

export default function ProblemLayout({ children }: PropsWithChildren) {
  return (
    <div className="flex-1 min-h-0 flex flex-col overflow-hidden bg-zinc-950 text-zinc-100">
      {children}
    </div>
  );
}
