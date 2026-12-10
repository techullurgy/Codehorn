'use server'

import { backend, BackendError } from "../libs/backend"
import { ActionResult, ContestDetail, ContestStatus, ContestSummary, Leaderboard } from "../types/Contest"

/** All contests, newest first. Empty if the backend has none or is down. */
export async function listContests(status?: ContestStatus): Promise<ContestSummary[]> {
  try {
    return await backend<ContestSummary[]>(`/api/contests${status ? `?status=${status}` : ""}`)
  } catch {
    return []
  }
}

/** One contest, or null if there is none (the problems come only once it is live). */
export async function getContest(id: string): Promise<ContestDetail | null> {
  try {
    return await backend<ContestDetail>(`/api/contests/${encodeURIComponent(id)}`)
  } catch {
    return null
  }
}

export async function getLeaderboard(id: string, limit = 100): Promise<Leaderboard | null> {
  try {
    return await backend<Leaderboard>(`/api/contests/${encodeURIComponent(id)}/leaderboard?limit=${limit}`)
  } catch {
    return null
  }
}

const failure = (e: unknown): { ok: false, message: string } => ({
  ok: false,
  message: e instanceof BackendError ? (e.status === 401 ? "Log in first" : e.message) : "Something went wrong, please try again",
})

export async function registerForContest(id: string, displayName?: string): Promise<ActionResult<ContestDetail>> {
  try {
    return { ok: true, value: await backend<ContestDetail>(`/api/contests/${encodeURIComponent(id)}/register`, { method: "POST", body: displayName ? { displayName } : {} }) }
  } catch (e) {
    return failure(e)
  }
}

export async function unregisterFromContest(id: string): Promise<ActionResult<ContestDetail>> {
  try {
    return { ok: true, value: await backend<ContestDetail>(`/api/contests/${encodeURIComponent(id)}/register`, { method: "DELETE" }) }
  } catch (e) {
    return failure(e)
  }
}

/** What time the backend thinks it is (any contest's stats carry it); the browser's own clock when there is none to ask. */
export async function getBackendNow(contestId?: string): Promise<string> {
  if (contestId) {
    try {
      return (await backend<{ serverTime: string }>(`/api/contests/${encodeURIComponent(contestId)}/stats`)).serverTime
    } catch { /* fall through */ }
  }
  return new Date().toISOString()
}
