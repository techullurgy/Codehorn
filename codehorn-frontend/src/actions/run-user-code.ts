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
export type RunResult = { ok: true, value: RunOutcome } | { ok: false, message: string }

export const runUserCode: (request: RunRequest) => Promise<RunResult> = async ({ slug, language, code, testcases, inputNames }) => {
  try {
    const result = await backend<ApiRunResult>("/api/run", {
      method: "POST",
      body: { problemSlug: slug, language, code, customTestcases: toCustomTestcases(testcases, inputNames) },
    })
    return { ok: true, value: toRunOutcome(result, inputNames) }
  } catch (e) {
    return { ok: false, message: e instanceof BackendError ? e.message : "Could not run the code" }
  }
}
