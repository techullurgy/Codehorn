import { cookies } from "next/headers"

/**
 * The one place that talks to the backend. Everything goes through the gateway (`/api/...`); the frontend knows
 * nothing about the services behind it. Only used from server code (server actions, server components).
 */
export const TOKEN_COOKIE = "codehorn_token"

export const gatewayUrl = () => process.env.GATEWAY_API_URL || "http://localhost:8080"

export class BackendError extends Error {
  constructor(public status: number, public code: string, message: string) {
    super(message)
  }
}

type Options = {
  method?: "GET" | "POST" | "PUT" | "DELETE"
  body?: unknown
  /** Send the logged in user's token (default). `false` for calls that must be anonymous. */
  auth?: boolean
}

export async function readToken(): Promise<string | undefined> {
  return (await cookies()).get(TOKEN_COOKIE)?.value
}

/** Calls the gateway and returns the parsed JSON. Throws [BackendError] on a non 2xx answer. */
export async function backend<T>(path: string, { method = "GET", body, auth = true }: Options = {}): Promise<T> {
  const token = auth ? await readToken() : undefined
  return call<T>(path, { method, body }, token, auth)
}

async function call<T>(path: string, { method, body }: Pick<Options, "method" | "body">, token: string | undefined, retryAnonymously: boolean): Promise<T> {
  const headers: Record<string, string> = { Accept: "application/json" }
  if (body !== undefined) headers["Content-Type"] = "application/json"
  if (token) headers.Authorization = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(`${gatewayUrl()}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      cache: "no-store",
    })
  } catch (e) {
    throw new BackendError(503, "BACKEND_UNREACHABLE", `The backend is not reachable (${gatewayUrl()})`)
  }

  const text = await response.text()
  const json = text ? safeJson(text) : null
  // The gateway refuses a whole request for a token that expired. The pages that need no login must keep working
  // (the person is simply logged out), so ask again without it (reads only: a submit must never silently become an anonymous one); the ones that do need a login will answer 401 themselves.
  if (response.status === 401 && token && retryAnonymously && method === "GET" && json?.code === "INVALID_TOKEN") {
    return call<T>(path, { method, body }, undefined, false)
  }
  if (!response.ok) {
    const message = json?.message ?? json?.details ?? json?.error ?? `Backend answered ${response.status}`
    throw new BackendError(response.status, json?.code ?? `HTTP_${response.status}`, message)
  }
  return json as T
}

function safeJson(text: string): any {
  try { return JSON.parse(text) } catch { return null }
}
