import assert from "node:assert/strict";
import { client, login, contest, seed, sleep, calls } from "./client.js";
const api = await login(),
  guest = client();
const call = (op, d = {}, s = 200) => api("command", { op, ...d }, s);
const list = async (kind, cid = 0) =>
  (await api("page?export=true&kind=" + kind + "&cid=" + cid)).rows;
if (!(await list("赛事")).length) await seed(api);
const events = await list("赛事"),
  main = events.find((x) => x.title.startsWith("滨江")),
  cid = main.id,
  other = events.find((x) => x.title.startsWith("新秀")).id;
const add = (cid, title, fee = 0, cap = 20, state = "开放") =>
  call("新建票档", { cid, title, fee, cap, state }).then((r) => r.id);
const reg = (cid, tid, size = 1, offset = 0, extra = {}) => {
  const d = {
    op: "报名",
    cid,
    tid,
    size,
    ticketRev: 1,
    rev: cid === main.id ? main.rev : 1,
    batch: crypto.randomUUID(),
    ...extra,
  };
  for (let i = 0; i < size; i++) {
    d["name" + i] =
      [
        "林远",
        "程星",
        "顾宁",
        "宋晴",
        "徐舟",
        "方一",
        "任然",
        "沈嘉",
        "余川",
        "陶禾",
      ][i + offset] || "选手" + (i + offset);
    d["phone" + i] = "1380000" + String(i + offset).padStart(4, "0");
    ["海风队", i % 2 ? "女单" : "男单", "浦东", "3 年", "M"].forEach(
      (v, j) => (d["a" + i + "_" + j] = v),
    );
  }
  return d;
};
const self = (passcode) => guest("command", { op: "自查", passcode });
const pay = (p, fee = 6800) =>
  call("登记缴费", { cid, id: p.id, rev: 1, fee, memo: "现场收据 " + p.id });
await guest("page?kind=赛事", null, 401);
await guest("command", { op: "自查" }, 403, false, false);
await call("新建赛事", { ...contest, fields: "一；二；三；四；五；六" }, 409);
const tid = await add(cid, "公开组", 6800, 12),
  free = await add(cid, "高校邀请组", 0, 8),
  paused = await add(cid, "青少年组", 3000, 8, "暂停");
await call("新增渠道", { cid, title: "东岸羽毛球俱乐部" });
await call("新增渠道", { cid, title: "滨江体育协会" });
const channel = (await list("渠道", cid))[1].code;
await call("发布公告", {
  cid,
  title: "检录安排",
  body: "上午 8 时 30 分开始检录，请从北门进入 1 号馆。",
});
await guest("command", reg(cid, paused), 404);
await guest("command", reg(cid, tid, 6), 400);
await guest("command", { ...reg(cid, tid, 2), a1_3: "" }, 400);
await guest("command", { ...reg(cid, tid, 2), a1_1: "混双" }, 409);
assert.equal((await list("选手", cid)).length, 0);
const body = reg(cid, tid, 5, 0, { channel });
const { passes } = await guest("command", body);
await guest("command", body, 409);
await guest("command", reg(cid, tid, 2), 409);
assert.equal((await list("选手", cid)).length, 5);
assert.equal((await list("渠道", cid))[1].used, 5);
assert.equal((await list("选手", cid))[0].answers.split("；").length, 5);
await guest("command", { op: "自查", passcode: crypto.randomUUID() }, 404);
await call("登记缴费", { cid, id: passes[0].id, rev: 1, fee: 1 }, 409);
for (const p of passes) {
  await pay(p);
  const card = await self(p.passcode);
  assert.equal(card.title, p.title);
  assert(!card.phone && !card.passcode);
  await call("扫码签到", { cid: other, scan: card.scan }, 404);
  await call("扫码签到", { cid, scan: card.scan });
  await call("扫码签到", { cid, scan: card.scan }, 409);
  await guest(
    "command",
    { op: "申请退款", cid, passcode: p.passcode, memo: "退赛" },
    409,
  );
}
const more = (await guest("command", reg(cid, tid, 3, 5))).passes;
await pay(more[0]);
await pay(more[1]);
await guest("command", {
  op: "申请退款",
  cid,
  passcode: more[0].passcode,
  memo: "行程冲突",
});
await call("手动签到", { cid, id: more[0].id, rev: 3 }, 409);
await call("确认退款", { cid, id: more[0].id, rev: 3, memo: "收据原额退还" });
await call("确认退款", { cid, id: more[0].id, rev: 4, memo: "重复" }, 409);
const scan = (await self(more[1].passcode)).scan;
const clash = await Promise.all([
  api("command", { op: "扫码签到", cid, scan }, 0, true),
  guest(
    "command",
    { op: "申请退款", cid, passcode: more[1].passcode, memo: "退赛" },
    0,
    true,
  ),
]);
assert.deepEqual(clash.sort(), [200, 409]);
if ((await self(more[1].passcode)).state === "退款中")
  await call("确认退款", { cid, id: more[1].id, rev: 3, memo: "原额退还" });
await call("取消报名", { cid, id: more[2].id, rev: 1 });
assert.equal(
  (await list("收支", cid)).reduce((a, x) => a + x.amount, 0),
  (await list("日报", cid))[0].amount,
);
console.log(
  "5 fields, 5 contacts, channel, duplicate, QR, fee, refund conflict, daily ledger OK",
);
const staff = crypto.randomUUID();
await call("新建账号", {
  cid,
  login: "judge27",
  label: "值场裁判",
  kind: "referee",
  password: staff,
});
const judge = client();
await judge("login", { login: "judge27", password: staff });
await judge("page?kind=选手&cid=" + other, null, 403);
await judge("page?kind=选手&export=true&cid=" + cid, null, 403);
assert.equal((await judge("page?kind=赛事")).total, 1);
await judge("command", { op: "抽签", cid, mode: "单败淘汰" }, 403);
const aid = (await list("员工"))[0].id;
await call("停用账号", { id: aid, rev: 1 });
await judge("session", null, 401);
await call("随机分组", { cid, groups: 2 });
const first = (await list("成绩", cid))[0];
await call("手动分组", { cid, id: first.id, rev: first.rev, pool: "第1组" });
await call("抽签", { cid, mode: "单败淘汰" });
await call("抽签", { cid, mode: "单败淘汰" }, 409);
await call("随机分组", { cid, groups: 2 }, 409);
const roster = await list("成绩", cid);
const opening = await list("赛程", cid);
assert.equal(opening.length, 7);
assert.equal(
  opening.filter((g) => g.state === "轮空").length,
  8 - roster.length,
);
const scored = opening.find((g) => g.state === "待录分");
await call("录分", { cid, id: scored.id, hs: 1, vs: 1 }, 409);
await call("录分", { cid, id: scored.id, hs: 2, vs: 1 });
await call("录分", { cid, id: scored.id, hs: 0, vs: 2 }, 409);
for (let i = 0; i < roster.length - 2; i++) {
  const g = (await list("赛程", cid)).find((x) => x.state === "待录分");
  await call("录分", { cid, id: g.id, hs: i % 2 ? 2 : 0, vs: i % 2 ? 0 : 2 });
}
const final = (await list("赛程", cid)).at(-1);
assert.equal(final.state, "已完赛");
assert.ok(final.winner);
const win = roster.find((r) => r.id === final.winner),
  otherPlayer = roster.find((r) => r.id !== final.winner);
const imp = {
  cid,
  size: 2,
  eid0: win.id,
  name0: win.title,
  score0: "冠军",
  eid1: otherPlayer.id,
  name1: "错误姓名",
  score1: "八强",
};
await call("导入成绩", imp, 409);
assert.ok((await list("成绩", cid)).every((r) => !r.score));
imp.name1 = otherPlayer.title;
await call("导入成绩", imp);
await call("导入成绩", imp, 409);
const fix = {
  cid,
  eid0: otherPlayer.id,
  score0: "前八名",
  rev: otherPlayer.rev + 1,
  memo: "核对成绩册后统一名次写法",
};
await call("更正成绩", { ...fix, rev: 1 }, 409);
await call("更正成绩", fix);
assert.equal((await list("更正记录", cid)).length, 3);
assert.ok((await self(passes[0].passcode)).fixtures.length);
console.log(
  "scope, session invalidation, " +
    roster.length +
    " players, " +
    (8 - roster.length) +
    " byes, 7 fixtures, winner, import rollback and versioned revision OK",
);
const alt = await add(other, "积分组");
await guest("command", reg(other, alt, 1, 0, { channel }), 404);
const second = (await guest("command", reg(other, alt, 5))).passes;
for (const p of second)
  await call("手动签到", { cid: other, id: p.id, rev: 1 });
await call("随机分组", { cid: other, groups: 1 });
await call("抽签", { cid: other, mode: "分组循环" });
const matches = await list("赛程", other);
assert.equal(
  new Set(matches.map((x) => [x.home, x.away].sort().join("-"))).size,
  10,
);
for (const m of matches)
  await call("录分", { cid: other, id: m.id, hs: 2, vs: 1 });
assert.equal(
  (await list("积分", other)).reduce((n, r) => n + r.points, 0),
  30,
);
assert.equal((await self(second[1].passcode)).standings.length, 5);
const unscored = roster.find((r) => r.id !== win.id && r.id !== otherPlayer.id);
await call(
  "导入成绩",
  {
    ...imp,
    eid1: second[0].id,
    name1: second[0].title,
    eid0: unscored.id,
    name0: unscored.title,
  },
  404,
);
console.log(
  "round robin 5 entrants 10 unique games 30 points, cross-event import denied",
);
const limited = (
  await api("command", {
    ...contest,
    title: "公开赛资格赛",
    cap: 2,
    perorder: 1,
    standby: 4,
  })
).id;
const one = await add(limited, "单人组", 0, 1),
  two = await add(limited, "新人组", 0, 5),
  three = await add(limited, "青年组", 0, 5);
async function race(t) {
  await sleep(900);
  const a = await Promise.all(
    Array.from({ length: 8 }, (_, i) =>
      guest(
        "command",
        reg(limited, t[i % t.length], 1, 10 * t[0] + i),
        0,
        true,
      ),
    ),
  );
  assert.equal(a.filter((x) => x === 200).length, 1);
  assert.equal(a.filter((x) => x === 409).length, 7);
  console.log(
    "8 parallel requests, " + t.length + " tier(s): 1 success + 7 conflicts",
  );
}
await race([one]);
await race([two, three]);
assert.equal((await list("选手", limited)).length, 2);
const wait = (await guest("command", reg(limited, one, 1, 987, { wait: "是" })))
  .passes[0];
assert.equal((await self(wait.passcode)).position, 1);
await call("候补转正", { cid: limited, id: wait.id, rev: 1 }, 409);
const old = (await list("选手", limited)).find(
  (x) => x.ticket === "单人组" && x.state === "已缴费",
);
await call("取消报名", { cid: limited, id: old.id, rev: 1 });
await call("候补转正", { cid: limited, id: wait.id, rev: 1 });
assert.equal((await self(wait.passcode)).state, "已缴费");
assert.ok((await list("审计")).some((x) => x.state === "拒绝"));
assert.notEqual(free, tid);
console.log("standby, release and promotion OK; HTTP responses", calls);
