import { expect, test } from "@playwright/test";

const BRAND = "rgb(244, 228, 9)"; // #f4e409

test.describe("design", () => {
  test("the primary action uses the brand yellow", async ({ page }) => {
    await page.goto("/problems");
    await expect(page.locator("#navbar-register")).toHaveCSS("background-color", BRAND);
  });

  test("the theme switch changes the page and is remembered", async ({ page }) => {
    await page.goto("/problems");
    const dark = await page.evaluate(() => getComputedStyle(document.body).backgroundColor);

    await page.click('#theme-switcher button[title="Light theme"]');
    await expect(page.locator("html")).toHaveClass(/global-theme-light/);
    const light = await page.evaluate(() => getComputedStyle(document.body).backgroundColor);
    expect(light).not.toBe(dark);

    await page.reload();
    await expect(page.locator("html")).toHaveClass(/global-theme-light/);
    await expect(page.locator("#navbar-register")).toHaveCSS("background-color", BRAND);
  });
});
