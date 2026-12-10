import { expect, test } from "@playwright/test";
import { advanceClock, api, createContest, loginAs, PY_OK, PY_WRONG, resetFake, submitInEditor, tokenOf } from "./fake";

test.beforeEach(async () => {
  await resetFake();
});

test.describe("contest listing", () => {
  test("shows the seeded upcoming and past contests in their sections", async ({ page }) => {
    await page.goto("/contests");
    await expect(page.locator("#contests-upcoming #contest-card-weekly-1")).toContainText("Weekly Contest 1");
    await expect(page.locator("#contests-upcoming #contest-card-weekly-1")).toHaveAttribute("data-status", "REGISTRATION_OPEN");
    await expect(page.locator("#contests-past #contest-card-warmup-1")).toContainText("Warm-up Contest");
    await expect(page.locator("#contests-live")).toContainText("Nothing is running right now.");
  });

  test("a contest that starts moves to the live section, and to the past one when it ends", async ({ page }) => {
    const id = await createContest({ startsInMinutes: 30, durationMinutes: 20 });
    await page.goto("/contests");
    await expect(page.locator(`#contests-upcoming #contest-card-${id}`)).toBeVisible();
    await advanceClock(31 * 60);
    await page.reload();
    await expect(page.locator(`#contests-live #contest-card-${id}`)).toBeVisible();
    await advanceClock(30 * 60);
    await page.reload();
    await expect(page.locator(`#contests-past #contest-card-${id}`)).toBeVisible();
  });

  test("a cancelled contest is listed as cancelled", async ({ page }) => {
    const id = await createContest();
    const admin = await tokenOf("admin");
    expect((await api(`/api/admin/contests/${id}`, { method: "DELETE", token: admin.token })).status).toBe(200);
    await page.goto("/contests");
    await expect(page.locator(`#contests-cancelled #contest-card-${id}`)).toHaveAttribute("data-status", "CANCELLED");
  });

  test("no contests at all shows the empty state", async ({ page }) => {
    await api("/__fake/scenarios/empty", { method: "POST" });
    await page.goto("/contests");
    await expect(page.locator("#contests-empty")).toBeVisible();
  });

  test("the backend being down shows the empty state, not a crash", async ({ page }) => {
    await api("/__fake/faults", { method: "POST", body: { path: "/api/contests", method: "GET", status: 503 } });
    await page.goto("/contests");
    await expect(page.locator("#contests-empty")).toBeVisible();
  });
});

test.describe("contest registration", () => {
  test("a visitor is asked to log in", async ({ page }) => {
    await page.goto("/contests/weekly-1");
    await expect(page.locator("#contest-status")).toHaveText("Registration open");
    await expect(page.locator("#contest-login-link")).toBeVisible();
    await expect(page.locator("#contest-register-btn")).toHaveCount(0);
    await expect(page.locator("#contest-problems-hidden")).toContainText("revealed when the contest starts");
  });

  test("register, see it counted, unregister", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/contests/weekly-1");
    await expect(page.locator("#contest-registered")).toHaveText("0");
    await page.click("#contest-register-btn");
    await expect(page.locator("#contest-registered-badge")).toBeVisible();
    await expect(page.locator("#contest-registered")).toHaveText("1");
    await page.click("#contest-unregister-btn");
    await expect(page.locator("#contest-register-btn")).toBeVisible();
    await expect(page.locator("#contest-registered")).toHaveText("0");
  });

  test("registration closes 15 minutes before the start", async ({ page, context }) => {
    await loginAs(context);
    const id = await createContest({ startsInMinutes: 30 });
    await page.goto(`/contests/${id}`);
    await expect(page.locator("#contest-register-btn")).toBeVisible();
    await advanceClock(16 * 60);
    await page.reload();
    await expect(page.locator("#contest-status")).toHaveText("Registration closed");
    await expect(page.locator("#contest-note")).toHaveText("Registration is closed.");
    await expect(page.locator("#contest-register-btn")).toHaveCount(0);
  });

  test("the backend refusing a registration shows its message", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/contests/weekly-1");
    await api("/__fake/faults", { method: "POST", body: { path: "/api/contests/weekly-1/register", method: "POST", status: 409, body: '{"code":"REGISTRATION_CLOSED","message":"Registration closed 15 minutes before the contest start"}' } });
    await page.click("#contest-register-btn");
    await expect(page.locator("#contest-error")).toContainText("Registration closed 15 minutes before the contest start");
  });

  test("an unknown contest is a 404", async ({ page }) => {
    expect((await page.goto("/contests/nope"))?.status()).toBe(404);
  });
});

test.describe("a live contest", () => {
  test("problems appear, solving counts and the leaderboard follows", async ({ page, context }) => {
    const me = await loginAs(context);
    const id = await createContest({ startsInMinutes: 30, durationMinutes: 60 });
    await page.goto(`/contests/${id}`);
    await page.click("#contest-register-btn");
    await expect(page.locator("#contest-registered-badge")).toBeVisible();
    await expect(page.locator("#contest-problems-hidden")).toBeVisible();
    await expect(page.locator("#leaderboard-empty")).toContainText("fills once the contest starts");

    await advanceClock(31 * 60);
    await page.reload();
    await expect(page.locator("#contest-status")).toHaveText("Live");
    await expect(page.locator("#contest-problem-two-sum")).toContainText("100 pts");
    await expect(page.locator("#contest-problem-valid-parentheses")).toContainText("200 pts");
    await expect(page.locator("#leaderboard-live")).toBeVisible();

    // a wrong answer first, then a correct one: the problem is solved with one wrong attempt
    await page.click("#contest-solve-two-sum");
    await expect(page).toHaveURL(new RegExp(`/problems/two-sum\\?contest=${id}`));
    await expect(page.locator("#contest-badge")).toBeVisible();
    await submitInEditor(page, "two-sum", PY_WRONG, `?contest=${id}`);
    await expect(page.locator("#submission-kind")).toHaveAttribute("data-kind", "CONTEST");
    await submitInEditor(page, "two-sum", PY_OK, `?contest=${id}`);
    await expect(page.locator("#submission-kind").last()).toContainText("Counted in the contest");

    await page.goto(`/contests/${id}`);
    const row = page.locator(`#leaderboard-row-${me.id}`);
    await expect(row).toBeVisible();
    await expect(row.getByTestId("rank")).toHaveText("1");
    await expect(row.getByTestId("score")).toHaveText("100");
    await expect(row.locator('[data-slug="two-sum"]')).toContainText("(-1)");
    await expect(row).toContainText("you");
  });

  test("the leaderboard updates by itself while the contest is live", async ({ page, context }) => {
    const me = await loginAs(context);
    const id = await createContest({ startsInMinutes: 30 });
    const t = await tokenOf("demo");
    expect((await api(`/api/contests/${id}/register`, { method: "POST", token: t.token, body: {} })).status).toBe(201);
    await advanceClock(31 * 60);
    await page.goto(`/contests/${id}`);
    await expect(page.locator("#leaderboard-empty")).toBeVisible();
    const sub = await api("/api/submit", { method: "POST", token: t.token, body: { problemSlug: "valid-parentheses", language: "python", code: PY_OK, contestId: id } });
    expect(sub.status).toBe(200);
    await expect(page.locator(`#leaderboard-row-${me.id} [data-testid=score]`)).toHaveText("200", { timeout: 15_000 });
  });

  test("an unregistered user cannot submit to it", async ({ page, context }) => {
    await loginAs(context);
    const id = await createContest({ startsInMinutes: 30 });
    await advanceClock(31 * 60);
    await page.goto(`/contests/${id}`);
    await expect(page.locator("#contest-note")).toHaveText("Registration is closed.");
    let message = "";
    page.on("dialog", (d) => {
      message = d.message();
      void d.dismiss();
    });
    await page.goto(`/problems/two-sum?contest=${id}`);
    await page.selectOption("#editor-language-select", "python");
    await page.getByText("Show Console").click();
    await page.click("#codehorn-submit-btn");
    await expect.poll(() => message).toContain("not registered");
  });

  test("the live stream is open to the gateway's EventSource clients", async () => {
    const id = await createContest({ startsInMinutes: 30 });
    const t = await tokenOf("demo");
    const res = await fetch(`${process.env.FAKE_SERVER_URL ?? "http://localhost:8080"}/api/contests/${id}/leaderboard/stream?access_token=${t.token}`);
    expect(res.status).toBe(200);
    expect(res.headers.get("content-type")).toContain("text/event-stream");
    const reader = res.body!.getReader();
    const first = new TextDecoder().decode((await reader.read()).value);
    expect(first).toContain("event:leaderboard");
    await reader.cancel();
  });
});

test.describe("an ended contest", () => {
  test("keeps its leaderboard and practice counts as past contest", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/contests/warmup-1");
    await expect(page.locator("#contest-status")).toHaveText("Ended");
    await expect(page.locator("#contest-note")).toContainText("This contest is over");
    await expect(page.locator("#leaderboard-row-ada")).toContainText("ada");
    await expect(page.locator("#leaderboard-row-ada").getByTestId("rank")).toHaveText("1");
    await expect(page.locator("#leaderboard-row-linus").getByTestId("score")).toHaveText("3");
    await expect(page.locator("#leaderboard-count")).toHaveText("3 ranked");
    await expect(page.locator("#contest-problem-two-sum")).toContainText("Practice");

    await submitInEditor(page, "two-sum", PY_OK, "?contest=warmup-1");
    await expect(page.locator("#submission-kind")).toContainText("Past contest");
  });

  test("a cancelled contest says so and hides its problems", async ({ page, context }) => {
    await loginAs(context);
    const id = await createContest();
    await api(`/api/admin/contests/${id}`, { method: "DELETE", token: (await tokenOf("admin")).token });
    await page.goto(`/contests/${id}`);
    await expect(page.locator("#contest-status")).toHaveText("Cancelled");
    await expect(page.locator("#contest-note")).toHaveText("This contest was cancelled.");
    await expect(page.locator("#contest-problems-hidden")).toContainText("cancelled");
  });
});
