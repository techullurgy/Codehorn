import { expect, test } from "@playwright/test";
import { browseAndRun, pause, scrollThrough } from "./helpers";

/** Flow 2: flow 1, then Submit, wait for the verdict and scroll through the new submission. */
test("flow 2: run code, then submit it", async ({ page, context }) => {
  test.setTimeout(300_000);
  await browseAndRun(page, context);

  await page.click("#codehorn-submit-btn");
  const details = page.locator("[id^=sub-details-]").last();
  await expect(details).toContainText(/Accepted|Wrong Answer|Error|Exceeded/, { timeout: 60_000 });
  await pause(page, 2500);
  await page.evaluate(() => {
    let el = document.querySelector("[id^=sub-details-]") as HTMLElement | null;
    while (el && el.scrollHeight <= el.clientHeight) el = el.parentElement;
    el?.setAttribute("id", "recording-submission-scroll");
  });
  await scrollThrough(page, "#recording-submission-scroll", { down: 2500, up: 1200 });
  await pause(page, 2500);
});
