import { BrowserContext, expect, Page } from "@playwright/test";
import { PY_OK, PY_WRONG, setCode } from "../helpers";

/** Talks to the fake server directly (its control API and the same routes the app uses). */
export const FAKE = process.env.FAKE_SERVER_URL ?? "http://localhost:8080";

export async function api<T = any>(path: string, init: { method?: string; body?: unknown; token?: string } = {}): Promise<{ status: number; body: T }> {
  const res = await fetch(`${FAKE}${path}`, {
    method: init.method ?? "GET",
    headers: { "content-type": "application/json", ...(init.token ? { Authorization: `Bearer ${init.token}` } : {}) },
    body: init.body === undefined ? undefined : JSON.stringify(init.body),
  });
  const text = await res.text();
  return { status: res.status, body: (text ? JSON.parse(text) : null) as T };
}

export const resetFake = () => api("/__fake/reset", { method: "POST" });
export const advanceClock = (seconds: number) => api("/__fake/clock", { method: "POST", body: { advanceSeconds: seconds } });
export const setSettings = (patch: Record<string, unknown>) =>
  api("/__fake/settings").then(({ body }) => api("/__fake/settings", { method: "PUT", body: { ...body, ...patch } }));
export const fakeNow = async (): Promise<Date> => new Date((await api("/__fake/state")).body.now);

export type Who = "demo" | "admin";
const CREDENTIALS = { demo: ["demo@codehorn.dev", "demo12345"], admin: ["admin@codehorn.dev", "admin12345"] } as const;

export async function tokenOf(who: Who): Promise<{ token: string; expiresAt: number; id: string }> {
  const [login, password] = CREDENTIALS[who];
  const { body } = await api("/api/auth/login", { method: "POST", body: { login, password } });
  return { token: body.token, expiresAt: body.expiresAt, id: body.user.id };
}

/** Logs the browser in without going through the form. */
export async function loginAs(context: BrowserContext, who: Who = "demo") {
  const t = await tokenOf(who);
  await context.addCookies([{ name: "codehorn_token", value: t.token, url: process.env.PLAYWRIGHT_BASE_URL ?? "http://localhost:3000" }]);
  return t;
}

/** A contest that starts [startsInMinutes] from the fake's now. */
export async function createContest(opts: { title?: string; startsInMinutes?: number; durationMinutes?: number; slugs?: string[] } = {}): Promise<string> {
  const admin = await tokenOf("admin");
  const start = new Date((await fakeNow()).getTime() + (opts.startsInMinutes ?? 60) * 60_000);
  const { status, body } = await api("/api/admin/contests", {
    method: "POST",
    token: admin.token,
    body: {
      title: opts.title ?? "E2E Contest",
      description: "made by the test",
      startTime: start.toISOString(),
      durationMinutes: opts.durationMinutes ?? 60,
      problems: (opts.slugs ?? ["two-sum", "valid-parentheses"]).map((problemSlug, i) => ({ problemSlug, points: 100 * (i + 1) })),
    },
  });
  expect(status, JSON.stringify(body)).toBe(201);
  return body.id;
}

/** Opens a problem, writes [code] in the editor and presses Submit; resolves when the verdict is shown. */
export async function submitInEditor(page: Page, slug: string, code: string, query = "") {
  await page.goto(`/problems/${slug}${query}`);
  await page.selectOption("#editor-language-select", "python");
  if (!(await page.locator("#codehorn-submit-btn").count())) {
    await page.getByText("Show Console").click();
    await expect(page.locator("#codehorn-submit-btn")).toBeVisible();
  }
  await setCode(page, code);
  await page.click("#codehorn-submit-btn");
  await expect(page.locator("[id^=sub-details-]").last()).toContainText(/Accepted|Wrong Answer|Error|Exceeded/, { timeout: 30_000 });
}

export { PY_OK, PY_WRONG };
