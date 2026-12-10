import { PropsWithChildren } from "react";
import NavBar from "./NavBar";

/** NavBar on top, the page scrolls below it. Shared by every page except the problem workspace. */
export default function SiteShell({ children }: PropsWithChildren) {
  return (
    <div className="h-screen w-screen flex flex-col font-sans overflow-hidden bg-zinc-950 text-zinc-100">
      <NavBar />
      <main className="flex-1 flex flex-col min-h-0 overflow-y-auto custom-minimal-scrollbar relative">
        {children}
      </main>
    </div>
  );
}
