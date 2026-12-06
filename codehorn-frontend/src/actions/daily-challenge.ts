'use server'

import { backend, readToken } from "../libs/backend"
import { DailyCalendar, DailyChallenge } from "../types/Dashboard"

/** Today's challenge (UTC day). Null if the backend has none or is down. */
export async function getTodaysChallenge(): Promise<DailyChallenge | null> {
  try {
    return await backend<DailyChallenge>("/api/daily-challenge/today")
  } catch {
    return null
  }
}

/** One month (yyyy-MM) of daily challenges; the user's progress is included when logged in. */
export async function getDailyCalendar(month?: string): Promise<DailyCalendar | null> {
  try {
    await readToken()
    return await backend<DailyCalendar>(`/api/daily-challenge/calendar${month ? `?month=${month}` : ""}`)
  } catch {
    return null
  }
}
