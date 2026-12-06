import { Problem, ProblemDifficulty, ProblemExample, ProblemStatus, ProblemTestCase } from "../types/Problem"
import { CodeLanguage, RunOutcome, Submission, SubmissionKind, TestcaseResult, Verdict } from "../types/Submission"

/**
 * Backend (gateway) answers -> the shapes the UI uses. Pure functions, no I/O.
 */

// ---- problems ---------------------------------------------------------------------------------------------

export type ApiProblem = {
  id: string
  title: string
  slug: string
  difficulty: ProblemDifficulty
  category: string
  acceptanceRate: number
  description: string
  examples: { id: number, input: string, output: string, explanation?: string | null }[]
  constraints: string[]
  hints: string[]
  editorial: string
  starterCode: Record<string, string>
  testcases: { id: string, input: string, expectedOutput: string, isSample: boolean }[]
  inputNames?: string[]
}

export function toProblem(p: ApiProblem, status: ProblemStatus = "Todo"): Problem {
  const names = p.inputNames ?? []
  return {
    id: p.id,
    title: p.title,
    slug: p.slug,
    difficulty: p.difficulty,
    category: p.category.split("/").map(c => c.trim()).filter(Boolean),
    acceptanceRate: p.acceptanceRate,
    description: p.description,
    examples: p.examples.map((e): ProblemExample => ({
      id: e.id,
      inputs: parseExampleInput(e.input, names),
      output: e.output,
      explanation: e.explanation ?? undefined,
    })),
    constraints: p.constraints,
    hints: p.hints,
    editorial: p.editorial,
    starterCode: p.starterCode ?? {},
    inputNames: names,
    status,
    testcases: p.testcases.map((t): ProblemTestCase => ({
      id: t.id,
      inputs: zipInputs(names, t.input.split("\n")),
      expectedOutput: t.expectedOutput,
    })),
  }
}

/** ["nums","target"] + ["[1,2]","3"] -> { nums: "[1,2]", target: "3" } */
export function zipInputs(names: string[], values: string[]): Record<string, string> {
  if (names.length === 0) return Object.fromEntries(values.map((v, i) => [`input ${i + 1}`, v]))
  return Object.fromEntries(names.map((n, i) => [n, values[i] ?? ""]))
}

/** "nums = [2,7,11,15], target = 9" -> { nums: "[2,7,11,15]", target: "9" } (the names tell where a value ends). */
export function parseExampleInput(text: string, names: string[]): Record<string, string> {
  if (names.length === 0) return { input: text }
  const marks: { name: string, at: number, valueFrom: number }[] = []
  let from = 0
  for (const name of names) {
    const m = new RegExp(`(^|[\\s,])${escapeRegExp(name)}\\s*=\\s*`).exec(text.slice(from))
    if (!m) return { input: text }
    const at = from + m.index + m[1].length
    const valueFrom = from + m.index + m[0].length
    marks.push({ name, at, valueFrom })
    from = valueFrom
  }
  return Object.fromEntries(marks.map((m, i) => {
    const end = i + 1 < marks.length ? marks[i + 1].at : text.length
    return [m.name, text.slice(m.valueFrom, end).trim().replace(/,$/, "").trim()]
  }))
}

const escapeRegExp = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")

/** What goes into the backend's `customTestcases`: one testcase per block, one value per line, blocks split by `---`. */
export function toCustomTestcases(testcases: ProblemTestCase[], names: string[]): string {
  return testcases
    .map(t => (names.length > 0 ? names : Object.keys(t.inputs)).map(n => (t.inputs[n] ?? "").trim()).join("\n"))
    .join("\n---\n")
}

// ---- verdicts, runs, submissions -------------------------------------------------------------------------

const VERDICTS: Verdict[] = ["Accepted", "Wrong Answer", "Time Limit Exceeded", "Compilation Error", "Runtime Error", "Memory Limit Exceeded"]

export function toVerdict(status: string): Verdict {
  return (VERDICTS as string[]).includes(status) ? (status as Verdict) : "Runtime Error"
}

/** `Verdict` enum of the submission service (WRONG_ANSWER) -> the words of the UI. */
export function verdictFromEnum(v: string | null | undefined): Verdict {
  switch (v) {
    case "ACCEPTED": return "Accepted"
    case "WRONG_ANSWER": return "Wrong Answer"
    case "COMPILE_ERROR": return "Compilation Error"
    case "TIME_LIMIT_EXCEEDED": return "Time Limit Exceeded"
    case "MEMORY_LIMIT_EXCEEDED": return "Memory Limit Exceeded"
    default: return "Runtime Error"
  }
}

export type ApiRunResult = {
  status: string
  runtime: number
  memory: number
  stdout?: string | null
  errorMessage?: string | null
  passedCount: number
  totalCount: number
  results?: { id: string, verdict: string, input: string, expected: string, actual: string, stdout: string, stderr: string }[]
}

export function toRunOutcome(r: ApiRunResult, names: string[]): RunOutcome {
  return {
    verdict: toVerdict(r.status),
    errorMessage: r.errorMessage ?? undefined,
    runtime: r.runtime,
    passedCount: r.passedCount,
    totalCount: r.totalCount,
    results: (r.results ?? []).map((c): TestcaseResult => ({
      verdict: toVerdict(c.verdict),
      inputs: zipInputs(names, c.input.split("\n")),
      expected: c.expected,
      actual: c.actual,
      stdout: c.stdout,
      stderr: c.stderr,
    })),
  }
}

/** The answer of `POST /api/submit`. */
export type ApiSubmitResult = {
  id: string
  language: string
  code: string
  status: string
  timestamp: string
  runtime: number
  memory: number
  compileError?: string | null
  failedTestCase?: { input: string, expected: string, actual: string, stdout?: string | null } | null
  kind?: SubmissionKind
  passedCount?: number
  totalCount?: number
}

export function toSubmissionFromSubmit(s: ApiSubmitResult, names: string[]): Submission {
  const verdict = toVerdict(s.status)
  return {
    id: s.id,
    language: s.language as CodeLanguage,
    code: s.code,
    verdict,
    timestamp: new Date(s.timestamp).getTime(),
    runtime: s.runtime,
    memory: s.memory,
    kind: s.kind,
    passedCount: s.passedCount,
    totalCount: s.totalCount,
    errorMessage: s.compileError ?? undefined,
    failedTestcaseResult: s.failedTestCase ? {
      verdict,
      inputs: zipInputs(names, s.failedTestCase.input.split("\n")),
      expected: s.failedTestCase.expected,
      actual: s.failedTestCase.actual,
      stdout: s.failedTestCase.stdout ?? "",
      stderr: "",
    } : undefined,
  }
}

/** An entry of `GET /api/submissions` or `GET /api/submissions/{id}`. */
export type ApiSubmission = {
  id: string
  problemSlug: string
  language: string
  code: string
  elapsedMillis: number
  kind: SubmissionKind
  verdict: string | null
  compilationError: string | null
  testcases: { testcaseId: string, verdict: string, input: string, expected: string, actual: string, stdout: string, error?: string | null }[]
  submittedAt: string
}

export function toSubmission(s: ApiSubmission, names: string[]): Submission {
  const verdict = verdictFromEnum(s.verdict)
  const failed = s.testcases.find(t => t.verdict !== "ACCEPTED")
  return {
    id: s.id,
    language: s.language.toLowerCase() as CodeLanguage,
    code: s.code,
    verdict,
    timestamp: new Date(s.submittedAt).getTime(),
    runtime: s.elapsedMillis,
    memory: 0,
    kind: s.kind,
    passedCount: s.testcases.filter(t => t.verdict === "ACCEPTED").length,
    totalCount: s.testcases.length,
    errorMessage: s.compilationError ?? failed?.error ?? undefined,
    failedTestcaseResult: failed ? {
      verdict,
      inputs: zipInputs(names, failed.input.split("\n")),
      expected: failed.expected,
      actual: failed.actual,
      stdout: failed.stdout,
      stderr: failed.error ?? "",
    } : undefined,
  }
}
