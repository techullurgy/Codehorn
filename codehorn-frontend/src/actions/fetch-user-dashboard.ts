'use server'

import { backend, readToken } from "../libs/backend"
import { ApiProblem } from "../libs/adapters"
import { CalendarDay, UserDashboard } from "../types/Dashboard"
import { getSession } from "./auth"

type ApiDashboard = {
  profile: { points: number }
  problemStats: { easySolved: number, mediumSolved: number, hardSolved: number, totalSolved: number }
  streak: { currentStreak: number }
  solvedProblemIds: string[]
  recentSubmissions: { problemSlug: string, status: string }[]
}

const EMPTY: UserDashboard = {
  easySolvedCount: 0, mediumSolvedCount: 0, hardSolvedCount: 0, streakPoints: 0, currentStreak: 0,
  solvedProblems: [], attemptedProblems: [], completedDailyChallenges: [], attemptedDailyChallenges: [],
}

/** Slugs the logged in user solved / tried. */
export async function fetchProgress(): Promise<{ solved: Set<string>, attempted: Set<string> }> {
  const dashboard = await fetchUserDashboard(null)
  return { solved: new Set(dashboard.solvedProblems), attempted: new Set(dashboard.attemptedProblems) }
}

/** The dashboard of the logged in user (the argument is kept for the callers, the session decides). Zeros when logged out. */
export async function fetchUserDashboard(_user: string | null): Promise<UserDashboard> {
  if (!(await readToken())) return EMPTY
  const session = await getSession()
  if (!session) return EMPTY
  try {
    const [d, problems, month] = await Promise.all([
      backend<ApiDashboard>(`/api/users/${session.id}/dashboard`),
      backend<ApiProblem[]>("/api/problems", { auth: false }),
      backend<{ days: CalendarDay[] }>("/api/daily-challenge/calendar").catch(() => ({ days: [] as CalendarDay[] })),
    ])
    const slugOfId = new Map(problems.map(p => [p.id, p.slug]))
    const solved = d.solvedProblemIds.map(id => slugOfId.get(id) ?? id)
    const attempted = [...new Set(d.recentSubmissions.filter(s => s.status !== "Accepted").map(s => s.problemSlug))]
      .filter(slug => !solved.includes(slug))
    return {
      easySolvedCount: d.problemStats.easySolved,
      mediumSolvedCount: d.problemStats.mediumSolved,
      hardSolvedCount: d.problemStats.hardSolved,
      streakPoints: d.profile.points,
      currentStreak: d.streak.currentStreak,
      solvedProblems: solved,
      attemptedProblems: attempted,
      completedDailyChallenges: month.days.filter(x => x.completed).map(x => x.date),
      attemptedDailyChallenges: [],
    }
  } catch {
    return EMPTY
  }
}
