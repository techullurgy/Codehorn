import { PropsWithChildren } from "react";
import NavBar from "../components/NavBar";

export default function ProblemsLayout({ children }: PropsWithChildren) {
  return (
    <div className="h-screen w-screen flex flex-col font-sans overflow-hidden bg-zinc-950 text-zinc-100">
      <NavBar />
      <main className="flex-1 flex flex-col min-h-0 overflow-y-auto custom-minimal-scrollbar relative">
        {children}
      </main>
    </div>
  );
}
