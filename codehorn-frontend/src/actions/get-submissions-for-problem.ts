'use server'

import { backend, readToken } from "../libs/backend"
import { ApiSubmission, toSubmission } from "../libs/adapters"
import { Submission } from "../types/Submission"
import { getProblemBySlug } from "./get-problem-by-slug"

/** The logged in user's submissions for a problem, newest first. Nothing for anonymous users (their results are not stored per user). */
export const getSubmissionsForProblem: (problemSlug: string) => Promise<Submission[]> = async (problemSlug) => {
  if (!(await readToken())) return []
  try {
    const [list, problem] = await Promise.all([
      backend<ApiSubmission[]>(`/api/submissions?problemSlug=${encodeURIComponent(problemSlug)}`),
      getProblemBySlug(problemSlug),
    ])
    return list.map(s => toSubmission(s, problem.inputNames))
  } catch {
    return []
  }
}
