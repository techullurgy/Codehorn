import { defineConfig, devices } from "@playwright/test";

/** Records flows as video. `pnpm record` (see README). One .webm per test lands in recordings/. */
export default defineConfig({
  testDir: "./e2e-record",
  testMatch: "**/*.record.ts",
  outputDir: "./recordings",
  workers: 1,
  retries: 0,
  reporter: "list",
  use: {
    ...devices["Desktop Chrome"],
    baseURL: "http://localhost:3000",
    viewport: { width: 1440, height: 900 },
    video: { mode: "on", size: { width: 1440, height: 900 } },
    deviceScaleFactor: 1,
    trace: "off",
    launchOptions: { executablePath: process.env.PW_CHROMIUM_PATH || undefined, args: ["--no-sandbox"] },
  } as any,
});
