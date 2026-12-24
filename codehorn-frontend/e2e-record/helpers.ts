import { expect, Page, test } from "@playwright/test";
import { api, loginAs, resetFake, tokenOf } from "../e2e/fake/fake";
import { PY_OK } from "../e2e/helpers";

/**
 * Shared by the recorded flows. Flow 1, recorded as video: landing page, pick a problem, read description / solutions / submissions,
 * switch language (starter snippet reloads), look at test cases, write code, Run, read the results.
 * Run with `pnpm record` (needs the fake server, see README "Recording flows").
 */
export const pause = (page: Page, ms = 1200) => page.waitForTimeout(ms);

/** Smooth-scrolls an element down and back up so a viewer can follow it. */
export async function scrollThrough(page: Page, selector: string, { down = 2200, up = 1000 } = {}) {
  await page.evaluate(
    async ({ selector, down, up }) => {
      const el = document.querySelector(selector) as HTMLElement | null;
      if (!el) return;
      const glide = (to: number, ms: number) =>
        new Promise<void>((done) => {
          const from = el.scrollTop, t0 = performance.now();
          const tick = (t: number) => {
            const k = Math.min(1, (t - t0) / ms);
            el.scrollTop = from + (to - from) * (k < 0.5 ? 2 * k * k : 1 - Math.pow(-2 * k + 2, 2) / 2);
            k < 1 ? requestAnimationFrame(tick) : done();
          };
          requestAnimationFrame(tick);
        });
      const max = el.scrollHeight - el.clientHeight;
      if (max <= 0) return;
      await glide(max, down);
      await new Promise((r) => setTimeout(r, 500));
      await glide(0, up);
    },
    { selector, down, up },
  );
}

/** Tags the console's scrollable body (the one below the Test Cases / Run Results tabs) so scrollThrough can find it. */
export async function tagConsoleBody(page: Page) {
  await page.evaluate(() => {
    const tabs = document.querySelector('button[title="Run Results"]')!.parentElement!.parentElement!;
    (tabs.nextElementSibling as HTMLElement).id = "recording-console-body";
  });
}

/** Reveals [code] in the editor a few characters at a time, like typing. */
export async function typeInEditor(page: Page, code: string) {
  const visible = `(() => window.monaco.editor.getEditors().filter((e) => e.getDomNode()?.isConnected && e.getDomNode().offsetParent !== null).at(-1))()`;
  await page.evaluate(`(${visible}).setValue("")`);
  for (let i = 0; i < code.length; i += 3) {
    await page.evaluate(`(${visible}).setValue(${JSON.stringify(code.slice(0, i + 3))})`);
    await page.waitForTimeout(35);
  }
}


/** Landing page to results of a Run, the steps flow 1 and flow 2 have in common. */
export async function browseAndRun(page: Page, context: import("@playwright/test").BrowserContext) {
  // The site follows the theme stored by its own switcher (dark is the default).
  if (test.info().project.name.endsWith("light")) await context.addInitScript(() => localStorage.setItem("codehorn-theme", "light"));
  await resetFake();
  await loginAs(context);
  const t = await tokenOf("demo");
  for (const code of ["x = 1 + 2 + 3 # fake:verdict=WRONG_ANSWER", PY_OK]) {
    await api("/api/submit", { method: "POST", token: t.token, body: { problemSlug: "two-sum", language: "python", code } });
  }

  // 1. Landing page
  await page.goto("/");
  await expect(page.locator("#problems-row-two-sum")).toBeVisible();
  await pause(page, 2500);
  await page.hover("#problems-row-two-sum");
  await pause(page);

  // 2. Select the problem
  await page.click("#solve-btn-two-sum");
  await expect(page).toHaveURL(/\/problems\/two-sum$/);
  await page.waitForFunction(() => (window as any).monaco?.editor?.getEditors?.()[0]?.getValue().includes("twoSum"));
  await pause(page, 2000);

  // 3. Description
  await scrollThrough(page, "#detail-left-description");
  await pause(page);

  // 4. Solutions (the editorial tab)
  await page.getByRole("button", { name: "Editorial" }).click();
  await expect(page.locator("#detail-left-editorial")).toBeVisible();
  await pause(page);
  await scrollThrough(page, "#detail-left-editorial");
  await pause(page);

  // 5. Submissions
  await page.getByRole("button", { name: "Submissions", exact: true }).click();
  await expect(page.locator('[id^="sub-item-"]').first()).toBeVisible();
  await pause(page, 1800);
  await page.evaluate(() => {
    let el = document.querySelector('[id^="sub-item-"]')?.parentElement as HTMLElement | null;
    while (el && el.scrollHeight <= el.clientHeight) el = el.parentElement;
    el?.setAttribute("id", "recording-submissions-scroll");
  });
  await scrollThrough(page, "#recording-submissions-scroll", { down: 1500, up: 800 });
  await pause(page);
  await page.getByRole("button", { name: "Description" }).click();
  await pause(page, 800);

  // 6. Starter code loads for each language as it is switched
  for (const [value, snippet] of [["javascript", "twoSum"], ["cpp", "twoSum"], ["java", "twoSum"], ["python", "twoSum"]] as const) {
    await page.selectOption("#editor-language-select", value);
    await page.waitForFunction((s) => (window as any).monaco.editor.getEditors().some((e: any) => e.getValue().includes(s)), snippet);
    await pause(page, 2200);
  }

  // 7. Test cases, then (empty) test results
  const tab = (name: string) => page.getByTitle(name, { exact: true });
  if (!(await tab("Test Cases").isVisible())) await page.locator("button", { hasText: /console/i }).first().click().catch(() => {});
  await tagConsoleBody(page);
  await tab("Test Cases").click();
  await pause(page, 1500);
  await scrollThrough(page, "#recording-console-body", { down: 1800, up: 900 });
  await tab("Run Results").click();
  await pause(page, 2000);

  // 8. Write the code, run it, wait for the results
  await typeInEditor(page, PY_OK);
  await pause(page, 1500);
  await page.click("#codehorn-run-btn");
  await expect(page.locator("#run-verdict")).toBeVisible({ timeout: 60_000 });
  await pause(page, 2500);

  // 9. Read the results
  await scrollThrough(page, "#recording-console-body", { down: 2200, up: 1000 });
  await pause(page, 2500);
}
