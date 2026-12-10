import { expect, Page } from "@playwright/test";

let counter = 0;
/** A user nobody used before, so repeated runs against the same backend do not collide. */
export const freshUser = () => {
  const id = `${Date.now().toString(36)}${counter++}`;
  return { username: `e2e_${id}`, email: `e2e_${id}@example.com`, password: "e2e-password-1" };
};

export async function register(page: Page, user = freshUser()) {
  await page.goto("/register");
  await page.fill("#auth-username", user.username);
  await page.fill("#auth-email", user.email);
  await page.fill("#auth-password", user.password);
  await page.click("#auth-submit");
  await expect(page.locator("#navbar-username")).toHaveText(user.username);
  return user;
}

/** Replaces the editor content (Monaco) with the given source. */
export async function setCode(page: Page, code: string) {
  // Wait for the editor to hold the starter code, so nothing replaces what is typed below.
  await page.waitForFunction(() => (window as any).monaco?.editor?.getEditors?.().some((e: any) => e.getDomNode()?.isConnected && e.getValue().includes("twoSum")));
  // A language switch can still be swapping the starter code in on a slow machine: set, let it settle, and set again if it was overwritten.
  const read = () => page.evaluate(() => (() => { const es = (window as any).monaco.editor.getEditors(); return es.filter((e: any) => e.getDomNode()?.isConnected && e.getDomNode().offsetParent !== null).at(-1) ?? es.at(-1); })().getValue());
  for (let attempt = 0; attempt < 5; attempt++) {
    await page.evaluate((c) => (() => { const es = (window as any).monaco.editor.getEditors(); return es.filter((e: any) => e.getDomNode()?.isConnected && e.getDomNode().offsetParent !== null).at(-1) ?? es.at(-1); })().setValue(c), code);
    await page.waitForTimeout(800);
    if ((await read()) === code) return;
  }
  expect(await read()).toBe(code);
}

export const PY_OK = `class Solution:
    def twoSum(self, nums, target):
        seen = {}
        for i, n in enumerate(nums):
            if target - n in seen:
                return [seen[target - n], i]
            seen[n] = i
        return []
`;
export const PY_WRONG = `class Solution:
    def twoSum(self, nums, target):
        return [0, 0]
`;
export const PY_BROKEN = `class Solution:
    def twoSum(self, nums, target):
        return [0,
`;
