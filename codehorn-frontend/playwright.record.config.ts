import { defineConfig, devices } from "@playwright/test";

/**
 * Records flows as video, once per variant: desktop / mobile, light / dark. `pnpm record` (see README).
 * One .webm per flow and variant lands in recordings/<variant>/<flow>/. Set RECORD_VARIANTS=desktop-dark,... to record fewer.
 */
const size = { desktop: { width: 1440, height: 900 }, mobile: { width: 412, height: 915 } };
const variants = (["desktop-light", "desktop-dark", "mobile-light", "mobile-dark"] as const).filter(
  (v) => !process.env.RECORD_VARIANTS || process.env.RECORD_VARIANTS.split(",").includes(v),
);

export default defineConfig({
  testDir: "./e2e-record",
  testMatch: "**/*.record.ts",
  workers: 1,
  retries: 0,
  reporter: "list",
  use: {
    baseURL: "http://localhost:3000",
    trace: "off",
    launchOptions: { executablePath: process.env.PW_CHROMIUM_PATH || undefined, args: ["--no-sandbox"] },
  },
  projects: variants.map((name) => {
    const mobile = name.startsWith("mobile");
    const viewport = mobile ? size.mobile : size.desktop;
    return {
      name,
      outputDir: `./recordings/${name}`,
      use: {
        ...devices[mobile ? "Pixel 7" : "Desktop Chrome"],
        viewport,
        video: { mode: "on" as const, size: viewport },
        deviceScaleFactor: 1,
      },
    };
  }),
});
