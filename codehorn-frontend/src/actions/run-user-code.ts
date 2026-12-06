'use server'

import { backend, BackendError } from "../libs/backend"
import { ApiRunResult, toCustomTestcases, toRunOutcome } from "../libs/adapters"
import { ProblemTestCase } from "../types/Problem"
import { CodeLanguage, RunOutcome } from "../types/Submission"

export type RunRequest = {
  slug: string
  language: CodeLanguage
  code: string
  testcases: ProblemTestCase[]
  inputNames: string[]
}

/** The "Run" button: the code is run against the testcases shown in the console (samples plus the user's own). */
export const runUserCode: (request: RunRequest) => Promise<RunOutcome> = async ({ slug, language, code, testcases, inputNames }) => {
  try {
    const result = await backend<ApiRunResult>("/api/run", {
      method: "POST",
      body: { problemSlug: slug, language, code, customTestcases: toCustomTestcases(testcases, inputNames) },
    })
    return toRunOutcome(result, inputNames)
  } catch (e) {
    throw new Error(e instanceof BackendError ? e.message : "Could not run the code")
  }
}
