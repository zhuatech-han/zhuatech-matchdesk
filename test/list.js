import { chromium } from "playwright";
import { base, env, seed, login } from "./client.js";
import assert from "node:assert/strict";
if (process.argv.includes("--seed")) await seed(await login());
const b = await chromium.launch({ channel: process.env.CHANNEL || "msedge" });
try {
  const p = await b.newPage({ locale: "zh-CN" });
  p.setDefaultTimeout(4500);
  p.on("pageerror", (e) => console.error(e.message));
  await p.goto(base + "/admin.html");
  await p.locator("[type=password]").fill(env.ADMIN_PASSWORD);
  const click = (t) =>
    p.getByRole("button", { name: t, exact: true }).first().click();
  await click("登录");
  for (const [width, height] of [
    [1440, 900],
    [390, 844],
  ]) {
    await p.setViewportSize({ width, height });
    await p.locator(".name:visible").first().waitFor();
    await click("下一页");
    await p
      .getByText("街道趣味运动会", { exact: true })
      .first()
      .waitFor({ state: "attached" });
    await p.getByLabel("关键词").fill("滨江");
    await p.getByLabel("关键词").press("Enter");
    await click("滨江羽毛球公开赛");
    await p.locator(".record-drawer").waitFor();
    await p.locator(".record-drawer").getByText("编辑赛事").click();
    await p.locator(".editor input").nth(1).fill("东岸体育中心 · 1 号馆");
    await click("确认提交");
    await p.getByText("编辑赛事成功").waitFor();
    assert.equal(await p.getByLabel("关键词").inputValue(), "滨江");
    await click("重置");
    await p.getByText(/共 9 条/).waitFor();
    await p.screenshot({ path: "review/v3/list-" + width + ".png" });
    console.log(width, "list, page, search, drawer, submit, reset OK");
  }
} finally {
  await b.close();
}
