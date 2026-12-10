export type ContestStatus = "REGISTRATION_OPEN" | "REGISTRATION_CLOSED" | "LIVE" | "ENDED" | "CANCELLED"

export type ContestSummary = {
  id: string
  title: string
  status: ContestStatus
  startTime: string
  endTime: string
  registrationClosesAt: string
  problemCount: number
  registeredCount: number
  attendingCount: number
}

export type ContestProblem = { problemSlug: string, points: number, order: number, fromContest: boolean, contestId: string }

export type ContestDetail = Omit<ContestSummary, "problemCount"> & {
  description: string
  durationMinutes: number
  registrationOpen: boolean
  /** Null when logged out. */
  registered: boolean | null
  problemCount: number
  /** Empty until the contest is live. */
  problems: ContestProblem[]
}

export type ProblemProgress = { solved: boolean, wrongAttempts: number, solvedAfterSeconds: number | null }

export type LeaderboardEntry = {
  rank: number
  userId: string
  displayName: string
  score: number
  solvedCount: number
  penaltySeconds: number
  problems: Record<string, ProblemProgress>
}

export type Leaderboard = { contestId: string, totalParticipants: number, updatedAt: string, entries: LeaderboardEntry[] }

export type ActionResult<T> = { ok: true, value: T } | { ok: false, message: string }
