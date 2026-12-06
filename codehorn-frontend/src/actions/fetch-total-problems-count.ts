'use server'

import { backend } from "../libs/backend"
import { ApiProblem } from "../libs/adapters"

export type ProblemTotals = { total: number, easy: number, medium: number, hard: number }

export async function fetchProblemTotals(): Promise<ProblemTotals> {
  const problems = await backend<ApiProblem[]>("/api/problems", { auth: false }).catch(() => [] as ApiProblem[])
  return {
    total: problems.length,
    easy: problems.filter(p => p.difficulty === "Easy").length,
    medium: problems.filter(p => p.difficulty === "Medium").length,
    hard: problems.filter(p => p.difficulty === "Hard").length,
  }
}

export async function fetchTotalProblemsCount(): Promise<number> {
  return (await fetchProblemTotals()).total
}
