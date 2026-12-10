'use server'

import { backend, BackendError, readToken } from "../libs/backend"
import { ActionResult } from "../types/Contest"
import { DailyStats, FullDashboard, MySubmission, UserProfile } from "../types/Profile"
import { getSession } from "./auth"

/** The whole dashboard of the logged in user, or null when logged out / the backend is down. */
export async function getMyDashboard(): Promise<FullDashboard | null> {
  const session = await getSession()
  if (!session) return null
  try {
    return await backend<FullDashboard>(`/api/users/${session.id}/dashboard`)
  } catch {
    return null
  }
}

export type ProfileForm = { fullName: string, bio: string, githubUrl: string, linkedInUrl: string }

export async function updateMyProfile(form: ProfileForm): Promise<ActionResult<UserProfile>> {
  const session = await getSession()
  if (!session) return { ok: false, message: "Log in first" }
  try {
    const body = {
      fullName: form.fullName.trim(),
      bio: form.bio.trim(),
      githubUrl: form.githubUrl.trim() || undefined,
      linkedInUrl: form.linkedInUrl.trim() || undefined,
    }
    return { ok: true, value: await backend<UserProfile>(`/api/users/${session.id}/profile`, { method: "PUT", body }) }
  } catch (e) {
    return { ok: false, message: e instanceof BackendError ? e.message : "Could not save the profile" }
  }
}

/** Every submission of the logged in user, newest first. */
export async function getMySubmissions(): Promise<MySubmission[]> {
  if (!(await readToken())) return []
  try {
    return await backend<MySubmission[]>("/api/submissions")
  } catch {
    return []
  }
}

/** Streak / totals of the daily challenges; null when logged out. */
export async function getDailyStats(): Promise<DailyStats | null> {
  if (!(await readToken())) return null
  try {
    return await backend<DailyStats>("/api/daily-challenge/me/stats")
  } catch {
    return null
  }
}
