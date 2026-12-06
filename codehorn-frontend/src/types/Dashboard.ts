
export type UserDashboard = {
  easySolvedCount: number,
  mediumSolvedCount: number,
  hardSolvedCount: number,
  /** Points (XP) the user earned. */
  streakPoints: number,
  currentStreak: number,
  /** Slugs. */
  solvedProblems: string[],
  attemptedProblems: string[],
  /** yyyy-mm-dd of the daily challenges the user completed on the day. */
  completedDailyChallenges: string[],
  attemptedDailyChallenges: string[],
}

export type Session = {
  id: string
  username: string
  email: string
  role: 'USER' | 'ADMIN'
}

export type DailyChallenge = {
  date: string
  problemSlug: string
  completed: boolean | null
  active: boolean
  secondsUntilReset: number | null
}

export type CalendarDay = { date: string, problemSlug: string, completed: boolean | null }

export type DailyCalendar = {
  month: string
  days: CalendarDay[]
  completedDays: number | null
  monthlyBadgeEarned: boolean | null
}
