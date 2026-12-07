import { Library, Trophy } from "lucide-react";
import Link from "next/link";
import { getSession } from "../../actions/auth";
import { fetchTotalProblemsCount } from "../../actions/fetch-total-problems-count";
import { fetchUserDashboard } from "../../actions/fetch-user-dashboard";
import { ThemeSwitcher } from "../../components/ThemeSwitcher";
import { LogoutButton } from "./LogoutButton";
import { LogoMark, Wordmark } from "./Logo";

export default async function NavBar() {
  const session = await getSession();

  const [
    { easySolvedCount, mediumSolvedCount, hardSolvedCount, streakPoints },
    totalProblems,
  ] = await Promise.all([fetchUserDashboard(null), fetchTotalProblemsCount()]);

  const solved = easySolvedCount + mediumSolvedCount + hardSolvedCount;

  return (
    <header className="sticky top-0 bg-zinc-950/85 backdrop-blur border-b border-zinc-800 text-zinc-100 px-4 md:px-6 h-14 flex items-center justify-between select-none z-30 shrink-0">
      <div className="flex items-center gap-6">
        <Link href="/problems" className="flex items-center gap-2.5 group" id="navbar-logo">
          <LogoMark />
          <Wordmark />
        </Link>

        <nav className="flex items-center gap-1">
          <Link
            id="navbar-problems-tab"
            href="/problems"
            className="relative flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-semibold text-zinc-100 hover:bg-zinc-900 transition-colors after:absolute after:left-3 after:right-3 after:-bottom-[13px] after:h-0.5 after:rounded-full after:bg-brand"
          >
            <Library className="w-3.5 h-3.5 text-accent" />
            <span className="hidden sm:inline">Problems</span>
          </Link>
        </nav>
      </div>

      <div className="flex items-center gap-3 md:gap-4">
        <div className="hidden lg:flex items-center gap-3 bg-zinc-900 border border-zinc-800 px-3 py-1.5 rounded-full text-xs font-medium whitespace-nowrap">
          <span className="text-zinc-500">Solved</span>
          <span className="font-bold font-mono text-zinc-100">
            {solved}
            <span className="text-zinc-500 font-medium"> / {totalProblems}</span>
          </span>
          <span className="h-3 w-px bg-zinc-800" />
          <span className="font-mono text-[11px] text-zinc-400">
            <span className="text-emerald-500">E {easySolvedCount}</span>{" · "}
            <span className="text-accent">M {mediumSolvedCount}</span>{" · "}
            <span className="text-rose-500">H {hardSolvedCount}</span>
          </span>
        </div>

        <div
          className="flex items-center gap-1.5 px-3 py-1.5 bg-brand text-brand-ink rounded-full whitespace-nowrap font-extrabold text-xs"
          title={`${streakPoints} experience points earned`}
        >
          <Trophy className="w-3.5 h-3.5" />
          <span>{streakPoints} XP</span>
        </div>

        <ThemeSwitcher />

        <div className="flex items-center gap-2 border-l border-zinc-800 pl-3 md:pl-4 h-8" id="navbar-account">
          {session ? (
            <>
              <div
                className="w-8 h-8 rounded-full bg-brand text-brand-ink flex items-center justify-center font-extrabold text-[11px]"
                title={session.email}
              >
                {session.username.slice(0, 2).toUpperCase()}
              </div>
              <span className="hidden md:inline text-xs font-semibold text-zinc-200" id="navbar-username">
                {session.username}
              </span>
              <LogoutButton />
            </>
          ) : (
            <>
              <Link href="/login" id="navbar-login" className="text-xs font-semibold text-zinc-300 hover:text-zinc-100 px-2">
                Log in
              </Link>
              <Link href="/register" id="navbar-register" className="btn-brand text-xs px-3.5 py-1.5 rounded-lg">
                Sign up
              </Link>
            </>
          )}
        </div>
      </div>
    </header>
  );
}
