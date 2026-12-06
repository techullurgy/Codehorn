'use server'

import { backend } from "../libs/backend"
import { ApiProblem, toProblem } from "../libs/adapters"
import { Problem, ProblemStatus } from "../types/Problem"
import { getSession } from "./auth"
import { fetchProgress } from "./fetch-user-dashboard"

export type ProblemQuery = {
  page?: number
  loadSize?: number
  query?: string
  difficulty?: string
  status?: string
  category?: string
}

export type ProblemPage = {
  problems: Problem[]
  /** Matching the filters, before paging. */
  total: number
  page: number
  pageCount: number
}

const DEFAULT_PAGE_SIZE = 20

/** Problems for the listing: filtered by the backend, status of the logged in user added, then paged here. */
export async function fetchProblems(q: ProblemQuery = {}): Promise<ProblemPage> {
  const params = new URLSearchParams()
  if (q.difficulty && q.difficulty !== "All") params.set("difficulty", q.difficulty)
  if (q.category && q.category !== "All") params.set("category", q.category)
  if (q.query?.trim()) params.set("search", q.query.trim())

  const [api, progress] = await Promise.all([
    backend<ApiProblem[]>(`/api/problems${params.size ? `?${params}` : ""}`, { auth: false }),
    getSession().then(s => (s ? fetchProgress() : null)),
  ])

  const statusOf = (slug: string): ProblemStatus =>
    progress?.solved.has(slug) ? "Solved" : progress?.attempted.has(slug) ? "Attempted" : "Todo"

  let problems = api.map(p => toProblem(p, statusOf(p.slug)))
  if (q.status && q.status !== "All") problems = problems.filter(p => p.status === q.status)

  const size = Math.max(1, Number(q.loadSize) || DEFAULT_PAGE_SIZE)
  const pageCount = Math.max(1, Math.ceil(problems.length / size))
  const page = Math.min(Math.max(1, Number(q.page) || 1), pageCount)
  return { problems: problems.slice((page - 1) * size, page * size), total: problems.length, page, pageCount }
}

/** Every category that exists ("Algorithms / Arrays" gives "Algorithms" and "Arrays"), for the filter. */
export async function fetchCategories(): Promise<string[]> {
  const api = await backend<ApiProblem[]>("/api/problems", { auth: false })
  const all = new Set<string>()
  api.forEach(p => p.category.split("/").map(c => c.trim()).filter(Boolean).forEach(c => all.add(c)))
  return ["All", ...[...all].sort()]
}
