import { expect, test } from "@playwright/test";
import { advanceClock, api, fakeNow, loginAs, PY_OK, resetFake, submitInEditor, tokenOf } from "./fake";

test.beforeEach(async () => {
  await resetFake();
});

const today = async () => (await api("/api/daily-challenge/today")).body as { problemSlug: string; date: string };

test.describe("daily challenge page", () => {
  test("a visitor sees today's problem and is asked to log in", async ({ page }) => {
    const t = await today();
    await page.goto("/daily");
    await expect(page.locator("#daily-date")).toHaveText(t.date);
    await expect(page.locator("#daily-title")).not.toBeEmpty();
    await expect(page.locator("#daily-state")).toContainText("Log in");
    await expect(page.locator("#daily-login-hint")).toBeVisible();
    await expect(page.locator("#daily-stats")).toHaveCount(0);
    await expect(page.locator("#daily-reset")).toContainText(":");
    await expect(page.locator("#daily-solve")).toHaveAttribute("href", `/problems/${t.problemSlug}`);
  });

  test("solving it on its day completes it, awards points and starts a streak", async ({ page, context }) => {
    await loginAs(context);
    const t = await today();
    await page.goto("/daily");
    await expect(page.locator("#daily-state")).toHaveText("Not solved yet");
    await expect(page.locator("#daily-stat-streak").getByTestId("value")).toHaveText("0");

    await page.click("#daily-solve");
    await expect(page).toHaveURL(new RegExp(`/problems/${t.problemSlug}$`));
    await expect(page.locator("#daily-challenge-badge")).toBeVisible();
    await submitInEditor(page, t.problemSlug, PY_OK);
    await expect(page.locator("#submission-kind")).toContainText("today's daily challenge");

    await page.goto("/daily");
    await expect(page.locator("#daily-state")).toHaveText("Solved today ✓");
    await expect(page.locator("#daily-today-card")).toHaveAttribute("data-completed", "true");
    await expect(page.locator("#daily-stat-completed").getByTestId("value")).toHaveText("1");
    await expect(page.locator("#daily-stat-points").getByTestId("value")).toHaveText("10");
    await expect(page.locator("#daily-stat-streak").getByTestId("value")).toHaveText("1");
    await expect(page.locator("#daily-solve")).toHaveText("Review it");
  });

  test("a wrong answer does not complete it", async ({ page, context }) => {
    await loginAs(context);
    const t = await today();
    await submitInEditor(page, t.problemSlug, "class Solution:\n    def f(self):\n        return 0");
    await expect(page.locator("#submission-kind")).toHaveAttribute("data-kind", "DAILY_CHALLENGE");
    await page.goto("/daily");
    await expect(page.locator("#daily-state")).toHaveText("Not solved yet");
    await expect(page.locator("#daily-stat-completed").getByTestId("value")).toHaveText("0");
  });

  test("the next day brings a new challenge and the streak survives until it ends", async ({ page, context }) => {
    await loginAs(context);
    const first = await today();
    const demo = await tokenOf("demo");
    expect((await api("/api/submit", { method: "POST", token: demo.token, body: { problemSlug: first.problemSlug, language: "python", code: PY_OK } })).status).toBe(200);

    await advanceClock(24 * 3600);
    await loginAs(context); // tokens last a day, the old one is gone with the clock
    const second = await today();
    expect(second.date).not.toBe(first.date);
    await page.goto("/daily");
    await expect(page.locator("#daily-date")).toHaveText(second.date);
    await expect(page.locator("#daily-state")).toHaveText("Not solved yet");
    await expect(page.locator("#daily-stat-streak").getByTestId("value")).toHaveText("1");
    await expect(page.locator("#daily-stat-completed").getByTestId("value")).toHaveText("1");

    await advanceClock(24 * 3600);
    await loginAs(context);
    await page.reload();
    await expect(page.locator("#daily-stat-streak").getByTestId("value")).toHaveText("0");
    await expect(page.locator("#daily-stat-longest").getByTestId("value")).toHaveText("1");
  });

  test("an expired login is treated as logged out, not as a broken page", async ({ page, context }) => {
    await loginAs(context);
    await advanceClock(25 * 3600);
    await page.goto("/daily");
    await expect(page.locator("#daily-title")).not.toBeEmpty();
    await expect(page.locator("#daily-login-hint")).toBeVisible();
    await expect(page.locator("#navbar-login")).toBeVisible();
    await page.goto("/profile");
    await expect(page).toHaveURL(/\/login$/);
  });

  test("a challenge scheduled by an admin shows up on its day", async ({ page }) => {
    const admin = await tokenOf("admin");
    const tomorrow = new Date((await fakeNow()).getTime() + 24 * 3600_000).toISOString().slice(0, 10);
    const put = await api(`/api/admin/daily-challenge/${tomorrow}`, { method: "PUT", token: admin.token, body: { problemSlug: "median-of-two-sorted-arrays" } });
    expect(put.status).toBe(200);
    await advanceClock(24 * 3600);
    await page.goto("/daily");
    await expect(page.locator("#daily-title")).toHaveText("Median of Two Sorted Arrays");
  });

  test("without problems there is no challenge", async ({ page }) => {
    await api("/__fake/scenarios/empty", { method: "POST" });
    await page.goto("/daily");
    await expect(page.locator("#daily-none")).toBeVisible();
  });

  test("the calendar marks the completed day", async ({ page, context }) => {
    await loginAs(context);
    const t = await today();
    const demo = await tokenOf("demo");
    await api("/api/submit", { method: "POST", token: demo.token, body: { problemSlug: t.problemSlug, language: "python", code: PY_OK } });
    const month = t.date.slice(0, 7);
    const cal = (await api(`/api/daily-challenge/calendar?month=${month}`, { token: demo.token })).body as { completedDays: number };
    expect(cal.completedDays).toBe(1);
    await page.goto("/daily");
    await expect(page.getByText("Daily Challenge Hub")).toBeVisible();
  });
});
