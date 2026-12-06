'use server'

import { cookies } from "next/headers"
import { backend, BackendError, readToken, TOKEN_COOKIE } from "../libs/backend"
import { Session } from "../types/Dashboard"

type AuthResponse = { token: string, expiresAt: number, user: Session }

export type AuthResult = { ok: true, session: Session } | { ok: false, message: string }

async function startSession(response: AuthResponse): Promise<AuthResult> {
  (await cookies()).set(TOKEN_COOKIE, response.token, {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    secure: process.env.COOKIE_SECURE === "true",
    expires: new Date(response.expiresAt * 1000),
  })
  return { ok: true, session: response.user }
}

const failure = (e: unknown): AuthResult => ({
  ok: false,
  message: e instanceof BackendError ? e.message : "Something went wrong, please try again",
})

export async function loginAction(login: string, password: string): Promise<AuthResult> {
  try {
    return await startSession(await backend<AuthResponse>("/api/auth/login", { method: "POST", body: { login, password }, auth: false }))
  } catch (e) {
    return failure(e)
  }
}

export async function registerAction(username: string, email: string, password: string): Promise<AuthResult> {
  try {
    return await startSession(await backend<AuthResponse>("/api/auth/register", { method: "POST", body: { username, email, password }, auth: false }))
  } catch (e) {
    return failure(e)
  }
}

export async function logoutAction(): Promise<void> {
  (await cookies()).delete(TOKEN_COOKIE)
}

/** Who is logged in, or null. A token that auth-service no longer accepts counts as logged out. */
export async function getSession(): Promise<Session | null> {
  if (!(await readToken())) return null
  try {
    return await backend<Session>("/api/auth/me")
  } catch {
    return null
  }
}
