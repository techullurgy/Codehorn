import { expect, test } from "@playwright/test";

test.describe("problem listing (real backend)", () => {
  test("/ goes to the listing, which shows the seeded problems", async ({ page }) => {
    await page.goto("/");
    await expect(page).toHaveURL(/\/problems$/);
    await expect(page.locator("#problems-row-two-sum")).toBeVisible();
    await expect(page.locator("#problems-row-two-sum")).toContainText("Easy");
  });

  test("filters by difficulty and by search, reset clears them", async ({ page }) => {
    await page.goto("/problems");
    const all = await page.locator("#problems-table tbody tr").count();

    await page.selectOption("#problem-difficulty-filter", "Hard");
    await expect(page).toHaveURL(/difficulty=Hard/);
    for (const badge of await page.locator("#problems-table tbody tr td:nth-child(3)").allTextContents()) {
      expect(badge.trim()).toBe("Hard");
    }

    await page.click("#problem-reset-filters-btn");
    await expect(page).toHaveURL(/\/problems$/);
    await expect(page.locator("#problems-table tbody tr")).toHaveCount(all);

    await page.fill("#problem-search-input", "two sum");
    await page.press("#problem-search-input", "Enter");
    await expect(page).toHaveURL(/query=two/);
    await expect(page.locator("#problems-row-two-sum")).toBeVisible();
  });

  test("nothing matching shows the empty state", async ({ page }) => {
    await page.goto("/problems?query=zzzzzzzzzzzz");
    await expect(page.getByText("No problems found matching active queries.")).toBeVisible();
  });

  test("opening a problem shows its description, examples and starter code", async ({ page }) => {
    await page.goto("/problems");
    await page.click("#solve-btn-two-sum");
    await expect(page).toHaveURL(/\/problems\/two-sum$/);
    await expect(page.locator("#detail-left-description")).toContainText("Two Sum");
    await expect(page.locator("#detail-left-description")).toContainText("nums = [2,7,11,15], target = 9");
    await page.waitForFunction(() => (window as any).monaco?.editor?.getEditors?.()[0]?.getValue().includes("twoSum"));
  });

  test("an unknown problem is a 404", async ({ page }) => {
    const response = await page.goto("/problems/no-such-problem");
    expect(response?.status()).toBe(404);
  });
});
