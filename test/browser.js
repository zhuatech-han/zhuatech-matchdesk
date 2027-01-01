import { chromium } from "playwright";
import assert from "node:assert/strict";
import fs from "node:fs";
import { base, env, contest, login } from "./client.js";
import write from "../frontend/node_modules/write-excel-file/node/index.js";
import { readSheet } from "../frontend/node_modules/read-excel-file/node/index.js";
const api = await login();
const call = (op, o) => api("command", { op, ...o });
const cid = (
  await api("command", {
    ...contest,
    title: "春季羽毛球挑战赛",
    venue: "滨江体育馆 · 羽毛球场",
    starts: "2027-04-16T09:00",
    ends: "2027-04-16T18:00",
    closes: "2027-04-15T20:00",
    opens: "2024-12-20T08:00",
    state: "开放",
    ...(+new Date() > Date.parse("2027-04-10")
      ? { starts: contest.starts, ends: contest.ends, closes: contest.closes }
      : {}),
  })
).id;
await call("新建票档", {
  cid,
  title: "公开组",
  fee: 5000,
  state: "开放",
  cap: 16,
});
await call("新建票档", {
  cid,
  title: "校园组",
  fee: 0,
  state: "开放",
  cap: 16,
});
await call("新增渠道", { cid, title: "江湾体育俱乐部" });
await call("发布公告", {
  cid,
  title: "场地安排",
  body: "选手请从东门进入，检录台设在一楼。",
});
const channel = (await api("page?kind=渠道&cid=" + cid)).rows[0].code;
const b = await chromium.launch({ channel: process.env.CHANNEL || "msedge" });
let errors = [];
fs.mkdirSync("review/v3", { recursive: true });
const context = await b.newContext({
  locale: "zh-CN",
  timezoneId: "Asia/Shanghai",
});
const p = await context.newPage(),
  u = await context.newPage();
for (const t of [p, u]) {
  t.setDefaultTimeout(6000);
  t.on("pageerror", (e) => errors.push(e.message));
  t.on("console", (m) => {
    if (m.type() === "error" && !m.text().includes("Failed to load resource"))
      errors.push(m.text().slice(0, 160));
  });
}
const button = (t, name) =>
  t.getByRole("button", { name, exact: true }).first();
const click = (t, name) => button(t, name).click();
const shot = async (t, n) => {
  await t.screenshot({
    path: "docs/images/" + n + ".png",
    animations: "disabled",
  });
};
const see = (t, name) => t.getByText(name, { exact: true }).first().waitFor();
const verify = async (t, w) =>
  assert(
    await t.evaluate(
      () =>
        document.documentElement.scrollWidth <= innerWidth &&
        [...document.querySelectorAll("dialog[open]")].every(
          (x) => x.scrollWidth <= x.clientWidth + 1,
        ),
    ),
    "overflow " + w + " " + t.url().split("?")[0],
  );
const desk = async (k) => {
  await click(p, k);
  await p.locator("h1").getByText(k, { exact: true }).waitFor();
  await p.locator(".pager,.empty").first().waitFor();
};
const confirm = async () => {
  await click(p, "确认提交");
  await p.locator(".editor").waitFor({ state: "hidden" });
  await p.locator(".pager,.empty").first().waitFor();
};
try {
  await p.goto(base + "/admin.html");
  await p.locator("[type=password]").waitFor();
  await shot(p, "login");
  await p.locator("[type=password]").fill(env.ADMIN_PASSWORD);
  await click(p, "登录");
  await p.locator(".pager").waitFor();
  await u.goto(base);
  await u.locator(".race").first().waitFor();
  for (const [width, height] of [
    [1440, 900],
    [1366, 768],
    [768, 900],
    [721, 850],
    [720, 850],
    [421, 844],
    [420, 844],
    [390, 844],
    [360, 800],
    [320, 720],
  ]) {
    for (const t of [p, u]) {
      await t.setViewportSize({ width, height });
      await verify(t, width);
    }
    assert.equal(
      await p.locator(".desktop-record-table").isVisible(),
      width > 720,
    );
    if ([1440, 390, 360, 1366].includes(width)) {
      await shot(p, "list-" + width);
      await shot(u, "public-" + width);
    }
    await click(p, "春季羽毛球挑战赛");
    await p.locator(".record-drawer").waitFor();
    await verify(p, width);
    if ([1440, 390].includes(width)) await shot(p, "drawer-" + width);
    await click(p.locator(".record-drawer"), "编辑赛事");
    await verify(p, width);
    if ([1440, 390].includes(width)) await shot(p, "edit-" + width);
    await click(p, "取消");
    await click(p, "关闭详情");
    console.log(width, "both lists + drawer + editor OK");
  }
  await p.setViewportSize({ width: 1440, height: 900 });
  await u.setViewportSize({ width: 390, height: 844 });
  await p.route(
    "**/api/page?*",
    (r) => r.fulfill({ status: 503, json: { message: "读取失败" } }),
    { times: 1 },
  );
  await click(p, "查询");
  await see(p, "重试");
  await click(p, "重试");
  await p.locator(".pager").waitFor();
  await click(p, "编辑赛事");
  const name = p.locator(".editor input").first();
  await name.fill("测试输入保留");
  await p.route(
    "**/api/command",
    (r) => r.fulfill({ status: 409, json: { message: "版本冲突" } }),
    { times: 1 },
  );
  await click(p, "确认提交");
  await see(p, "版本冲突");
  assert.equal(await name.inputValue(), "测试输入保留");
  await click(p, "取消");
  await u.goto(base + "/?id=" + cid + "&channel=" + channel);
  await u.getByText("校园组", { exact: false }).first().waitFor();
  await shot(u, "race");
  await u.locator("[type=radio]").last().check();
  await u.getByLabel("报名人数").selectOption("2");
  const persons = ["邵宁", "江帆"];
  for (const [i, g] of (await u.locator(".grid").all()).entries()) {
    for (const [k, v] of Object.entries({
      姓名: persons[i],
      手机: "1380000700" + i,
      队名: "东岸队",
      区县: "杨浦",
      球龄: "2 年",
    }))
      await g.getByLabel(k).fill(v);
    await g.getByLabel("组别").selectOption("男单");
    await g.getByLabel("衣码").selectOption("M");
  }
  await verify(u, 390);
  await u
    .locator(".grid")
    .first()
    .evaluate((x) => x.parentElement.scrollIntoView());
  await shot(u, "form");
  await click(u, "提交报名");
  await see(u, "报名已提交，请分别保存查询码");
  const passcode = await u.locator(".entry p").first().innerText();
  await u.locator(".entry button").first().click();
  await u.locator(".pass canvas").waitFor();
  const qr = await u.locator(".pass canvas").screenshot();
  await desk("报名与检录");
  await click(p, "扫码签到");
  await p
    .locator("input[type=file]")
    .setInputFiles({ name: "pass.png", mimeType: "image/png", buffer: qr });
  await p.waitForFunction(
    () =>
      document.querySelector("dialog.editor input[required]").value.length ===
      36,
  );
  await confirm();
  await p
    .locator("tbody .record-status")
    .filter({ hasText: "已签到" })
    .first()
    .waitFor();
  await click(p, "手动签到");
  await confirm();
  await click(p, "随机分组");
  await p.locator(".editor input").fill("1");
  await confirm();
  await desk("赛程对阵");
  await click(p, "抽签");
  await confirm();
  assert.equal(await button(p, "抽签").count(), 0);
  await click(p, "录分");
  await p.locator(".editor input").nth(0).fill("2");
  await p.locator(".editor input").nth(1).fill("0");
  await shot(p, "score");
  await confirm();
  await desk("比赛成绩");
  const download = async (text) => {
    const [f] = await Promise.all([p.waitForEvent("download"), click(p, text)]);
    return readSheet(await f.path());
  };
  const data = await download("下载模板");
  assert.equal(data.length, 3);
  const winner = (await api("page?kind=赛程&cid=" + cid)).rows[0].winner;
  for (const r of data.slice(1))
    r[2] = Number(r[0]) === winner ? "冠军" : "亚军";
  const expected = data.find((r) => r[1] === "邵宁")[2];
  const file = "review/v3/input.xlsx";
  await write(data).toFile(file);
  await click(p, "导入成绩");
  await p.locator("input[type=file]").setInputFiles(file);
  await p.getByText(/2 条/).last().waitFor();
  await shot(p, "import");
  await confirm();
  await see(p, "亚军");
  const exported = await download("导出 Excel");
  assert.equal(exported.length, 3);
  assert.ok(exported.flat().includes("亚军"));
  await u.reload();
  await click(u, "我的参赛证");
  await u.getByLabel("查询码").fill(passcode);
  await click(u, "查询");
  await see(u, expected);
  await see(u, "我的赛程");
  await shot(u, "result");
  console.log(
    "503 retry / 409 retained / channel / 2 entrants / real QR decode / draw / score / XLSX import + export / private lookup OK",
  );
  for (const [k, n] of [
    ["赛程对阵", "bracket"],
    ["报名与检录", "roster"],
    ["报名票档", "tickets"],
    ["渠道业绩", "channels"],
    ["比赛成绩", "results"],
    ["赛事公告", "notices"],
    ["报名日报", "daily"],
    ["缴退费台账", "ledger"],
    ["成绩变更", "changes"],
    ["工作人员", "staff"],
    ["操作日志", "audit"],
    ["循环积分榜", "ranking"],
  ]) {
    await desk(k);
    if (!["操作日志", "工作人员"].includes(k)) {
      const sel = p.getByLabel("当前赛事"),
        opt = sel
          .locator("option")
          .filter({ hasText: k === "循环积分榜" ? "新秀羽毛球" : "滨江羽毛球" })
          .first();
      await sel.selectOption(await opt.getAttribute("value"));
      await p.locator(".pager").waitFor();
    }
    await verify(p, 1440);
    await shot(p, n);
    await p.setViewportSize({ width: 360, height: 800 });
    await verify(p, 360);
    if (["bracket", "roster", "ranking"].includes(n))
      await shot(p, n + "-mobile");
    await p.setViewportSize({ width: 1440, height: 900 });
  }
  await click(p, "退出");
  await see(p, "赛事管理登录");
  assert.deepEqual(errors, []);
  console.log("12 admin modules at 1440 and 360; 0 browser errors; logout OK");
} catch (e) {
  console.log(
    "Browser errors",
    errors,
    await p.locator("[role=alert]").allTextContents(),
    await u.locator("[role=alert]").allTextContents(),
  );
  await p.screenshot({ path: "review/v3/debug.png" });
  throw e;
} finally {
  await b.close();
}
