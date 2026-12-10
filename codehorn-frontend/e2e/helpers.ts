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
  // Only an editor that is on screen and editable counts (the submitted-source view is a read-only one): another one may be about to be removed (the console and the submissions view swap them).
  const visible = `(() => window.monaco?.editor?.getEditors?.().filter((e) => e.getDomNode()?.isConnected && e.getDomNode().offsetParent !== null && !e.getOption(window.monaco.editor.EditorOption.readOnly)).at(-1))()`;
  await page.waitForFunction(`${visible}?.getValue().includes("twoSum")`);
  // A language switch or a remount can still swap the starter code in on a slow machine: set, let it settle, and set again if it was overwritten.
  for (let attempt = 0; attempt < 6; attempt++) {
    await page.evaluate(`(${visible})?.setValue(${JSON.stringify(code)})`);
    await page.waitForTimeout(1000);
    if ((await page.evaluate(`(${visible})?.getValue()`)) === code) return;
  }
  expect(await page.evaluate(`(${visible})?.getValue()`)).toBe(code);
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
