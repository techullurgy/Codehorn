import { expect, test } from "@playwright/test";
import { api, loginAs, PY_OK, resetFake, setSettings, submitInEditor, tokenOf } from "./fake";

test.beforeEach(async () => {
  await resetFake();
});

test.describe("profile and submissions need a login", () => {
  test("both send a visitor to the login page", async ({ page }) => {
    await page.goto("/profile");
    await expect(page).toHaveURL(/\/login$/);
    await page.goto("/submissions");
    await expect(page).toHaveURL(/\/login$/);
  });

  test("the avatar in the navigation opens the profile", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/problems");
    await page.click("#navbar-profile");
    await expect(page).toHaveURL(/\/profile$/);
    await expect(page.locator("#profile-username")).toHaveText("demo");
  });
});

test.describe("profile", () => {
  test("a fresh account starts at zero", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/profile");
    await expect(page.locator("#stat-solved").getByTestId("value")).toHaveText("0");
    await expect(page.locator("#stat-submissions").getByTestId("value")).toHaveText("0");
    await expect(page.locator("#profile-points").getByTestId("value")).toHaveText("0");
    await expect(page.locator("#profile-recent-empty")).toBeVisible();
  });

  test("solving a problem shows in the stats, the points and the recent list", async ({ page, context }) => {
    await loginAs(context);
    // Solving the problem of the day is worth a bonus, and which problem that is depends on the date.
    const daily = (await api("/api/daily-challenge/today")).body.problemSlug as string;
    const points = daily === "two-sum" ? "20" : "10";
    await submitInEditor(page, "two-sum", "class Solution:\n    def twoSum(self, nums, target):\n        return [0, 0]");
    await submitInEditor(page, "two-sum", PY_OK);
    await page.goto("/profile");
    await expect(page.locator("#stat-solved").getByTestId("value")).toHaveText("1");
    await expect(page.locator("#stat-solved")).toContainText("E 1 · M 0 · H 0");
    await expect(page.locator("#stat-submissions").getByTestId("value")).toHaveText("2");
    await expect(page.locator("#stat-submissions")).toContainText("1 accepted");
    await expect(page.locator("#stat-acceptance").getByTestId("value")).toHaveText("50%");
    await expect(page.locator("#profile-points").getByTestId("value")).toHaveText(points);
    await expect(page.locator("#profile-ranking").getByTestId("value")).toHaveText("#1");
    await expect(page.locator("#profile-recent li")).toHaveCount(2);
    await expect(page.locator('#profile-recent li[data-status="Accepted"]')).toContainText("Two Sum");
    await expect(page.locator("#navbar-account")).toBeVisible();
    await expect(page.locator('[data-count="2"]')).toHaveCount(1);
  });

  test("editing the profile is saved", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/profile");
    await page.fill("#profile-fullname", "Demo Person");
    await page.fill("#profile-bio", "I like stacks.");
    await page.fill("#profile-github", "https://github.com/demo");
    await page.click("#profile-save");
    await expect(page.locator("#profile-status")).toHaveText("Profile saved");
    await page.reload();
    await expect(page.locator("#profile-fullname-text")).toHaveText("Demo Person");
    await expect(page.locator("#profile-bio-text")).toHaveText("I like stacks.");
    await expect(page.locator("#profile-github-link")).toHaveAttribute("href", "https://github.com/demo");
  });

  test("the backend refusing the save shows its message", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/profile");
    await api("/__fake/faults", { method: "POST", body: { path: "/api/users/*/profile", method: "PUT", status: 503, body: '{"code":"UNAVAILABLE","message":"Profiles are read-only right now"}' } });
    await page.click("#profile-save");
    await expect(page.locator("#profile-status")).toHaveText("Profiles are read-only right now");
  });

  test("ranking follows the points", async ({ page, context }) => {
    // the admin solves a Hard problem (30 points), so the demo user is second
    const admin = await tokenOf("admin");
    await api("/api/submit", { method: "POST", token: admin.token, body: { problemSlug: "median-of-two-sorted-arrays", language: "python", code: PY_OK } });
    await loginAs(context);
    await page.goto("/profile");
    await expect(page.locator("#profile-ranking").getByTestId("value")).toHaveText("#2");
  });
});

test.describe("my submissions", () => {
  test("lists them with what each one was for", async ({ page, context }) => {
    await loginAs(context);
    const t = await tokenOf("demo");
    const daily = (await api("/api/daily-challenge/today")).body.problemSlug as string;
    await api("/api/submit", { method: "POST", token: t.token, body: { problemSlug: daily === "two-sum" ? "valid-parentheses" : "two-sum", language: "python", code: "x = 1 + 2 + 3 # fake:verdict=WRONG_ANSWER" } });
    await api("/api/submit", { method: "POST", token: t.token, body: { problemSlug: daily, language: "python", code: PY_OK } });
    await page.goto("/submissions");
    await expect(page.locator("tbody tr")).toHaveCount(2);
    await expect(page.locator(`tr[data-kind="DAILY_CHALLENGE"]`)).toContainText("Accepted");
    await expect(page.locator(`tr[data-kind="NORMAL"]`)).toContainText("Wrong Answer");
  });

  test("shows queued and judging submissions as they move on", async ({ page, context }) => {
    await loginAs(context);
    const t = await tokenOf("demo");
    await setSettings({ queuedMillis: 3_600_000, judgingMillis: 3_600_000 });
    const sub = await api("/api/submissions", { method: "POST", token: t.token, body: { problemSlug: "two-sum", language: "python", code: PY_OK } });
    expect(sub.status).toBe(202);
    await page.goto("/submissions");
    await expect(page.locator(`#submission-row-${sub.body.id}`)).toContainText("Queued");
    await api("/__fake/clock", { method: "POST", body: { advanceSeconds: 3700 } });
    await page.reload();
    await expect(page.locator(`#submission-row-${sub.body.id}`)).toContainText("Judging");
    await api("/__fake/clock", { method: "POST", body: { advanceSeconds: 3700 } });
    await page.reload();
    await expect(page.locator(`#submission-row-${sub.body.id}`)).toContainText("Accepted");
  });

  test("a failed judging is shown as such", async ({ page, context }) => {
    await loginAs(context);
    const t = await tokenOf("demo");
    await api("/api/submissions", { method: "POST", token: t.token, body: { problemSlug: "two-sum", language: "python", code: "x = 1 + 2 + 3 # fake:verdict=INTERNAL_ERROR" } });
    await api("/__fake/clock", { method: "POST", body: { advanceSeconds: 5 } });
    await page.goto("/submissions");
    await expect(page.locator("tbody tr")).toContainText("Judging failed");
  });

  test("empty when nothing was submitted", async ({ page, context }) => {
    await loginAs(context);
    await page.goto("/submissions");
    await expect(page.locator("#submissions-empty")).toBeVisible();
  });
});
