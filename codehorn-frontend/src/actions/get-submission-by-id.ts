'use server'

import { backend } from "../libs/backend"
import { ApiSubmission, toSubmission } from "../libs/adapters"
import { Submission } from "../types/Submission"
import { getProblemBySlug } from "./get-problem-by-slug"

export const getSubmissionById: (submissionId: string) => Promise<Submission> = async (submissionId) => {
  const s = await backend<ApiSubmission>(`/api/submissions/${encodeURIComponent(submissionId)}`)
  const problem = await getProblemBySlug(s.problemSlug)
  return toSubmission(s, problem.inputNames)
}
