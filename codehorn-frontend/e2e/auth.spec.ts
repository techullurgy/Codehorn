import { expect, test } from "@playwright/test";
import { freshUser, register } from "./helpers";

test.describe("accounts (auth-service through the gateway)", () => {
  test("register logs in; log out and log in again with the username", async ({ page }) => {
    const user = await register(page);
    await page.reload();
    await expect(page.locator("#navbar-username")).toHaveText(user.username);

    await page.click("#navbar-logout");
    await expect(page.locator("#navbar-login")).toBeVisible();

    await page.goto("/login");
    await page.fill("#auth-login", user.username);
    await page.fill("#auth-password", user.password);
    await page.click("#auth-submit");
    await expect(page.locator("#navbar-username")).toHaveText(user.username);
  });

  test("a wrong password shows the backend's message", async ({ page }) => {
    const user = await register(page);
    await page.click("#navbar-logout");
    await page.goto("/login");
    await page.fill("#auth-login", user.email);
    await page.fill("#auth-password", "not-the-password");
    await page.click("#auth-submit");
    await expect(page.locator("#auth-error")).toBeVisible();
    await expect(page.locator("#navbar-username")).toHaveCount(0);
  });

  test("registering the same user twice is refused", async ({ page }) => {
    const user = await register(page);
    await page.click("#navbar-logout");
    await page.goto("/register");
    await page.fill("#auth-username", user.username);
    await page.fill("#auth-email", freshUser().email);
    await page.fill("#auth-password", user.password);
    await page.click("#auth-submit");
    await expect(page.locator("#auth-error")).toBeVisible();
  });
});
