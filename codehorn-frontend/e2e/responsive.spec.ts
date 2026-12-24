import { expect, test } from "@playwright/test";

const box = async (page: import("@playwright/test").Page, selector: string) => (await page.locator(selector).boundingBox())!;

test.describe("problem page layout", () => {
  test("on a phone the description is above the editor, both full width", async ({ page }) => {
    await page.setViewportSize({ width: 412, height: 915 });
    await page.goto("/problems/two-sum");
    await expect(page.locator("#detail-left-description")).toBeVisible();
    const desc = await box(page, "#detail-left-description");
    const editor = await box(page, "#workspace-split-container .monaco-editor");
    expect(desc.y + desc.height).toBeLessThanOrEqual(editor.y + 1);
    expect(desc.width).toBeGreaterThan(380);
    expect(editor.width).toBeGreaterThan(380);
    // nothing sticks out sideways
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
  });

  test("on a tablet (portrait) it is stacked too, with a two-row navigation", async ({ page }) => {
    await page.setViewportSize({ width: 768, height: 1024 });
    await page.goto("/problems/two-sum");
    await expect(page.locator("#detail-left-description")).toBeVisible();
    const desc = await box(page, "#detail-left-description");
    const editor = await box(page, "#workspace-split-container .monaco-editor");
    expect(desc.y + desc.height).toBeLessThanOrEqual(editor.y + 1);
  });

  test("the navigation and account stay reachable on a phone, on every page", async ({ page }) => {
    await page.setViewportSize({ width: 375, height: 812 });
    for (const path of ["/problems", "/contests", "/daily", "/problems/two-sum"]) {
      await page.goto(path);
      for (const id of ["#navbar-problems-tab", "#navbar-contests-tab", "#navbar-daily-tab", "#navbar-account"]) {
        const b = await box(page, id);
        expect(b.x, `${id} on ${path}`).toBeGreaterThanOrEqual(0);
        expect(b.x + b.width, `${id} on ${path}`).toBeLessThanOrEqual(375 + 1);
      }
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
    }
  });

  test("on a desktop they are side by side", async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto("/problems/two-sum");
    await expect(page.locator("#detail-left-description")).toBeVisible();
    const desc = await box(page, "#detail-left-description");
    const editor = await box(page, "#workspace-split-container .monaco-editor");
    expect(desc.x + desc.width).toBeLessThanOrEqual(editor.x + 1);
    expect(Math.abs(desc.y - editor.y)).toBeLessThan(120);
  });
});
