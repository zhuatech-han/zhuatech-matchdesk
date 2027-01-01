import fs from "node:fs";
import assert from "node:assert/strict";
export const env = Object.fromEntries(
  fs
    .readFileSync(process.env.MATCH_ENV || ".env.qa", "utf8")
    .trim()
    .split("\n")
    .map((x) => x.split("=")),
);
export const base = "http://127.0.0.1:" + env.WEB_PORT;
assert.equal(env.WEB_PORT, "18587", "请使用一次性测试库");
export let calls = 0;
export const sleep = (n = 140) => new Promise((r) => setTimeout(r, n));
export function client() {
  let cookie = "";
  return async (url, body, status = 200, fast = false, header = true) => {
    if (body && !fast) await sleep();
    const res = await fetch(base + "/api/" + url, {
      method: body ? "POST" : "GET",
      headers: {
        "Content-Type": "application/json",
        ...(header ? { "X-MatchDesk": "1" } : {}),
        cookie,
      },
      body: body && JSON.stringify(body),
    });
    if (res.headers.get("set-cookie"))
      cookie = res.headers.get("set-cookie").split(";")[0];
    const data = await res.json().catch(() => ({}));
    calls++;
    if (status)
      assert.equal(res.status, status, [url, body?.op, data.message].join(" "));
    return status ? data : res.status;
  };
}
const year = Math.max(2027, new Date().getFullYear() + 1);
export const contest = {
  op: "新建赛事",
  venue: "东岸体育中心 · 1 号馆",
  starts: year + "-06-20T09:00",
  ends: year + "-06-20T18:00",
  opens: "2026-12-15T00:00",
  closes: year + "-06-19T20:00",
  cap: 32,
  perorder: 5,
  fields: "队名；组别:男单/女单；区县；球龄；衣码:S/M/L",
  guide: "请提前 30 分钟携参赛凭证到检录台，按场地指引热身。",
  standby: 0,
  refunds: "允许",
  cover: "球场",
  state: "开放",
};
export async function login() {
  const api = client();
  await api("login", { login: "admin", password: env.ADMIN_PASSWORD });
  return api;
}
export async function seed(api) {
  for (const title of [
    "街道趣味运动会",
    "青少年羽毛球公开赛",
    "城市定向挑战赛",
    "东岸乒乓球邀请赛",
    "青少年围棋定级赛",
    "夏季三人篮球赛",
    "社区家庭接力赛",
    "新秀羽毛球积分赛",
    "滨江羽毛球公开赛",
  ]) {
    await api("command", {
      ...contest,
      title,
      state: title.includes("羽毛球")
        ? "开放"
        : title.includes("接力")
          ? "暂停"
          : "草稿",
    });
  }
}
