import { test } from "@playwright/test";
import { browseAndRun } from "./helpers";

/** Flow 1: landing page, pick a problem, read it, switch language, write code, Run, read the results. */
test("flow 1: browse a problem and run code", async ({ page, context }) => {
  test.setTimeout(240_000);
  await browseAndRun(page, context);
});
