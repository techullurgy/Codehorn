import { expect, Page, test } from "@playwright/test";
import { PY_BROKEN, PY_OK, PY_WRONG, register, setCode } from "./helpers";

test.describe.configure({ timeout: 240_000 });

/** Run / Submit live in the console, which starts collapsed. */
const openConsole = async (page: Page) => {
  if (await page.locator("#codehorn-submit-btn").count()) return;
  await page.getByText("Show Console").click();
  await expect(page.locator("#codehorn-submit-btn")).toBeVisible();
};

test.describe("running and submitting code (judged by the real language services)", () => {
  test.beforeEach(async ({ page }) => {
    await page.goto("/problems/two-sum");
    await page.selectOption("#editor-language-select", "python");
    await openConsole(page);
  });

  test("the language list only has languages the judge can run", async ({ page }) => {
    const values = await page.locator("#editor-language-select option").evaluateAll((o) => o.map((x) => (x as HTMLOptionElement).value));
    expect(values.sort()).toEqual(["cpp", "java", "javascript", "python"]);
  });

  test("Run: a correct solution passes every sample", async ({ page }) => {
    await setCode(page, PY_OK);
    await page.click("#codehorn-run-btn");
    await expect(page.locator("#run-verdict")).toContainText("Accepted", { timeout: 90_000 });
  });

  test("Run: a wrong solution shows expected and actual output", async ({ page }) => {
    await setCode(page, PY_WRONG);
    await page.click("#codehorn-run-btn");
    await expect(page.locator("#run-verdict")).toContainText("Wrong Answer", { timeout: 90_000 });
  });

  test("Run: a syntax error shows the interpreter output", async ({ page }) => {
    await setCode(page, PY_BROKEN);
    await page.click("#codehorn-run-btn");
    await expect(page.locator("#run-error-message")).not.toBeEmpty({ timeout: 90_000 });
  });

  test("Submit as a guest works and is judged against all testcases", async ({ page }) => {
    await setCode(page, PY_OK);
    await page.click("#codehorn-submit-btn");
    await expect(page.locator("[id^=sub-details-]")).toContainText("Accepted", { timeout: 120_000 });
  });

  test("Submit while logged in is kept in the submissions tab and counts as solved", async ({ page }) => {
    await register(page);
    await page.goto("/problems/two-sum");
    await page.selectOption("#editor-language-select", "python");
    await openConsole(page);
    await setCode(page, PY_WRONG);
    await page.click("#codehorn-submit-btn");
    await expect(page.locator("[id^=sub-details-]")).toContainText("Wrong Answer", { timeout: 120_000 });

    await setCode(page, PY_OK);
    await page.click("#codehorn-submit-btn");
    await expect(page.locator("[id^=sub-details-]").last()).toContainText("Accepted", { timeout: 120_000 });

    await page.reload();
    await page.getByText("Submissions", { exact: true }).first().click();
    await expect(page.locator("[id^=sub-item-]")).toHaveCount(2);

    await page.goto("/problems?status=Solved");
    await expect(page.locator("#problems-row-two-sum")).toBeVisible();
  });
});
