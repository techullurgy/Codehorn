import { Trophy } from "lucide-react";
import Link from "next/link";
import { getSession } from "../../actions/auth";
import { fetchTotalProblemsCount } from "../../actions/fetch-total-problems-count";
import { fetchUserDashboard } from "../../actions/fetch-user-dashboard";
import { ThemeSwitcher } from "../../components/ThemeSwitcher";
import { LogoutButton } from "./LogoutButton";
import { LogoMark, Wordmark } from "./Logo";
import { NavLinks } from "./NavLinks";

export default async function NavBar() {
  const session = await getSession();

  const [
    { easySolvedCount, mediumSolvedCount, hardSolvedCount, streakPoints },
    totalProblems,
  ] = await Promise.all([fetchUserDashboard(null), fetchTotalProblemsCount()]);

  const solved = easySolvedCount + mediumSolvedCount + hardSolvedCount;

  return (
    <header className="sticky top-0 bg-zinc-950/85 backdrop-blur border-b border-zinc-800 text-zinc-100 px-3 sm:px-4 lg:px-6 min-h-14 py-1.5 lg:py-0 flex flex-wrap lg:flex-nowrap items-center gap-x-3 select-none z-30 shrink-0">
      <Link href="/problems" className="flex items-center gap-2.5 group shrink-0" id="navbar-logo">
        <LogoMark />
        <Wordmark />
      </Link>

      {/* second row below lg, next to the logo from lg up */}
      <NavLinks />

      <div className="flex items-center gap-2 sm:gap-3 md:gap-4 ml-auto">
        <div className="hidden xl:flex items-center gap-3 bg-zinc-900 border border-zinc-800 px-3 py-1.5 rounded-full text-xs font-medium whitespace-nowrap">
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
          className="flex items-center gap-1.5 px-2.5 sm:px-3 py-1.5 bg-brand text-brand-ink rounded-full whitespace-nowrap font-extrabold text-xs"
          title={`${streakPoints} experience points earned`}
        >
          <Trophy className="w-3.5 h-3.5" />
          <span>{streakPoints} XP</span>
        </div>

        <ThemeSwitcher />

        <div className="flex items-center gap-2 border-l border-zinc-800 pl-2 sm:pl-3 md:pl-4 h-8" id="navbar-account">
          {session ? (
            <>
              <Link
                href="/profile"
                id="navbar-profile"
                className="flex items-center gap-2 rounded-full hover:opacity-90"
                title={`${session.email} · your profile`}
              >
                <span className="w-8 h-8 rounded-full bg-brand text-brand-ink flex items-center justify-center font-extrabold text-[11px]">
                  {session.username.slice(0, 2).toUpperCase()}
                </span>
                <span className="hidden lg:inline text-xs font-semibold text-zinc-200" id="navbar-username">
                  {session.username}
                </span>
              </Link>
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
