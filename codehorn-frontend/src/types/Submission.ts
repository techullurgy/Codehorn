
export type CodeLanguage = 'c' | 'cpp' | 'java' | 'python' | 'javascript'

/** Languages the judge can run today (C has no judge driver yet). */
export const JUDGED_LANGUAGES: CodeLanguage[] = ['javascript', 'python', 'cpp', 'java']

export type Verdict = 'Accepted' | 'Wrong Answer' | 'Time Limit Exceeded' | 'Compilation Error' | 'Runtime Error' | 'Memory Limit Exceeded'

export type TestcaseResult = {
  verdict: Verdict,
  inputs: Record<string, string>,
  stdout: string,
  stderr: string,
  expected: string,
  actual: string
}

/** What the "Run" button gets back. */
export type RunOutcome = {
  verdict: Verdict
  /** Compiler output when the code did not compile, or the error text of a crash. */
  errorMessage?: string
  runtime: number
  passedCount: number
  totalCount: number
  results: TestcaseResult[]
}

/** What decides a submission counts for something besides practice. */
export type SubmissionKind = 'NORMAL' | 'DAILY_CHALLENGE' | 'CONTEST' | 'PAST_CONTEST'

export interface Submission {
  id: string
  language: CodeLanguage
  code: string
  verdict: Verdict
  timestamp: number // in milliseconds
  runtime: number // in milliseconds
  memory: number // in MB (0 when the judge does not measure it)
  kind?: SubmissionKind
  passedCount?: number
  totalCount?: number
  /** Compiler output for a "Compilation Error", error text for a crash. */
  errorMessage?: string
  failedTestcaseResult?: TestcaseResult
}
