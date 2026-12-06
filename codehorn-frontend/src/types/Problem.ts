export interface Problem {
  id: string
  title: string
  slug: string
  difficulty: ProblemDifficulty
  /** "Algorithms / Arrays" arrives as ["Algorithms", "Arrays"] */
  category: string[]
  acceptanceRate: number
  description: string
  examples: ProblemExample[]
  constraints: string[]
  hints: string[],
  editorial: string
  /** Code to start from, by language (javascript, python, java, cpp). */
  starterCode: Partial<Record<string, string>>
  /** Names of the values of one testcase, in order (e.g. nums, target). */
  inputNames: string[]
  /** Todo for anonymous users. */
  status: ProblemStatus,
  /** Only the sample testcases; the hidden ones never leave the backend. */
  testcases: ProblemTestCase[]
}

export type ProblemDifficulty = 'Easy' | 'Medium' | 'Hard'

export type ProblemStatus = 'Todo' | 'Attempted' | 'Solved'

export interface ProblemTestCase {
  id: string
  inputs: Record<string, string>
  expectedOutput: string
}

export interface ProblemExample {
  id: number
  inputs: Record<string, string>
  output: string
  explanation?: string
}
