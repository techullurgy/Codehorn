export type UserProfile = {
  userId: string
  username: string
  email: string
  fullName: string
  avatarUrl: string
  bio: string
  githubUrl: string | null
  linkedInUrl: string | null
  points: number
  ranking: number
  joinedAt: string
}

export type RecentSubmission = {
  id: string
  problemId: string
  problemSlug: string
  problemTitle: string
  difficulty: "Easy" | "Medium" | "Hard"
  status: string
  language: string
  runtime: number
  timestamp: string
}

export type FullDashboard = {
  profile: UserProfile
  problemStats: { easySolved: number, mediumSolved: number, hardSolved: number, totalSolved: number }
  submissionStats: { totalSubmissions: number, acceptedSubmissions: number, acceptanceRate: number }
  streak: { currentStreak: number, maxStreak: number, lastActiveDate: string | null }
  recentSubmissions: RecentSubmission[]
  /** yyyy-mm-dd -> number of submissions. */
  activityMap: Record<string, number>
}

export type DailyStats = { currentStreak: number, longestStreak: number, totalCompleted: number, totalPoints: number, completedToday: boolean }

export type MySubmission = {
  id: string
  problemSlug: string
  language: string
  kind: "DAILY_CHALLENGE" | "CONTEST" | "PAST_CONTEST" | "NORMAL"
  contestId: string | null
  status: "QUEUED" | "JUDGING" | "JUDGED"
  verdict: string | null
  submittedAt: string
}
