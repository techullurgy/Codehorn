'use server'

import { backend } from "../libs/backend"
import { ApiProblem, toProblem } from "../libs/adapters"
import { Problem } from "../types/Problem"
import { getSession } from "./auth"
import { fetchProgress } from "./fetch-user-dashboard"

/** Throws a BackendError (404) for an unknown problem. */
export const getProblemBySlug: (slug: string) => Promise<Problem> = async (slug: string) => {
  const [api, progress] = await Promise.all([
    backend<ApiProblem>(`/api/problems/${encodeURIComponent(slug)}`, { auth: false }),
    getSession().then(s => (s ? fetchProgress() : null)),
  ])
  return toProblem(api, progress?.solved.has(slug) ? "Solved" : progress?.attempted.has(slug) ? "Attempted" : "Todo")
}
