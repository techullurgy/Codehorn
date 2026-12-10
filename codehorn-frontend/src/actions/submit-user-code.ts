'use server'

import { backend, BackendError } from "../libs/backend"
import { ApiSubmitResult, toSubmissionFromSubmit } from "../libs/adapters"
import { CodeLanguage, Submission } from "../types/Submission"

export type SubmitRequest = {
  slug: string
  language: CodeLanguage
  code: string
  inputNames: string[]
  /** Set when the problem was opened from a contest. */
  contestId?: string
}

/** The "Submit" button: judged against all testcases. Works without a login (practice); with one, daily challenge and contest rules apply. */
/** Errors come back as a value: the message of an error thrown by a server action is hidden in a production build. */
export type SubmitResult = { ok: true, value: Submission } | { ok: false, message: string }

export const submitUserCode: (request: SubmitRequest) => Promise<SubmitResult> = async ({ slug, language, code, inputNames, contestId }) => {
  try {
    const result = await backend<ApiSubmitResult>("/api/submit", {
      method: "POST",
      body: { problemSlug: slug, language, code, contestId },
    })
    return { ok: true, value: toSubmissionFromSubmit(result, inputNames) }
  } catch (e) {
    return { ok: false, message: e instanceof BackendError ? e.message : "Could not submit the code" }
  }
}
