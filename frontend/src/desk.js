// 知华科技 · MatchDesk
export const titles = {
  赛事: "赛事管理",
  选手: "报名与检录",
  票档: "报名票档",
  渠道: "渠道业绩",
  公告: "赛事公告",
  赛程: "赛程对阵",
  积分: "循环积分榜",
  成绩: "比赛成绩",
  更正记录: "成绩变更",
  日报: "报名日报",
  收支: "缴退费台账",
  员工: "工作人员",
  审计: "操作日志",
};
export const labels = {
  title: "名称",
  id: "编号",
  created: "登记时间",
  starts: "开赛时间",
  ends: "结束时间",
  opens: "开放报名",
  closes: "截止报名",
  venue: "比赛地点",
  cap: "人数上限",
  used: "已占名额",
  perorder: "单次人数上限",
  guide: "报名须知",
  fields: "自定义字段",
  cover: "封面",
  standby: "候补上限",
  refunds: "在线退款申请",
  fee: "费用（元）",
  amount: "净额（元）",
  arrived: "已签到",
  code: "渠道码",
  state: "状态",
  body: "公告内容",
  phone: "手机号",
  ticket: "票档",
  source: "渠道",
  pool: "组别",
  score: "成绩",
  answers: "报名资料",
  checked: "签到时间",
  memo: "备注",
  player: "姓名",
  eid: "参赛号",
  actor: "操作人",
  prior: "原成绩",
  duel: "对阵（参赛号）",
  mode: "赛制",
  hs: "主方得分",
  vs: "客方得分",
  winner: "胜方",
  points: "积分",
  wins: "胜场",
  played: "完赛场数",
  diff: "净胜分",
  orders: "报名次数",
  people: "提交人数",
  gross: "实收（元）",
  returned: "退款（元）",
  login: "账号",
  password: "密码",
  label: "姓名",
  kind: "岗位",
  competition: "授权赛事",
  target: "操作对象",
  groups: "组数",
  scan: "核验码",
  score0: "新成绩",
  result: "比分",
};
export const cols = {
  赛事: "state venue starts used cap arrived",
  选手: "state phone ticket fee source pool",
  票档: "state fee used cap",
  渠道: "state used amount",
  公告: "state body created",
  赛程: "state mode duel result winner",
  积分: "pool played wins diff points",
  成绩: "pool ticket score checked",
  更正记录: "eid prior score actor memo created",
  日报: "orders people arrived gross returned amount",
  收支: "eid player ticket amount actor memo created",
  员工: "state label kind competition",
  审计: "state actor target created",
};
export const states = {
  赛事: ["草稿", "开放", "暂停", "已抽签", "已结束"],
  票档: ["开放", "暂停"],
  选手: ["候补", "待缴费", "已缴费", "退款中", "已退款", "已取消", "已签到"],
  赛程: ["待晋级", "待录分", "已完赛", "轮空"],
  公告: ["已发布", "已撤下"],
  渠道: ["启用", "停用"],
  员工: ["启用", "停用"],
  审计: ["成功", "失败", "拒绝"],
};
export const options = {
  cover: ["球场", "跑道", "棋盘"],
  refunds: ["允许", "关闭"],
  kind: ["gate", "referee"],
  mode: ["单败淘汰", "分组循环"],
};
export const roles = { gate: "检录员", referee: "裁判", admin: "主管" };
export const editors = {
  新建赛事:
    "title venue starts ends opens closes cap perorder standby fields guide cover refunds state",
  新建票档: "title fee cap state",
  新增渠道: "title",
  发布公告: "title body",
  新建账号: "login label password kind",
  重置密码: "password",
  手动分组: "pool",
  随机分组: "groups",
  抽签: "mode",
  录分: "hs vs",
  更正成绩: "score0 memo",
  扫码签到: "scan",
  登记缴费: "fee memo",
  确认退款: "memo",
  驳回退款: "memo",
};
export const actions = {
  赛事: "新建赛事",
  票档: "新建票档",
  公告: "发布公告",
  渠道: "新增渠道",
  选手: "扫码签到 随机分组",
  赛程: "抽签",
  成绩: "导入成绩",
  员工: "新建账号",
};
export function show(r, k) {
  if (k === "result") return r.hs == null ? "—" : r.hs + " ∶ " + r.vs;
  if (k === "kind") return roles[r[k]];
  if (k === "score" && !r.score) return "未发布";
  if (["amount", "fee", "gross", "returned"].includes(k))
    return (r[k] / 100).toFixed(2);
  if (["starts", "ends", "opens", "closes", "created", "checked"].includes(k))
    return r[k]?.replace("T", " ").slice(0, 16) || "—";
  return r[k] === 0 ? 0 : r[k] || "—";
}
export function type(k) {
  if (["starts", "ends", "opens", "closes"].includes(k))
    return "datetime-local";
  if (["cap", "fee", "standby", "perorder", "groups", "hs", "vs"].includes(k))
    return "number";
  return k === "password" ? "password" : "text";
}
export async function api(url, body, login = "") {
  const res = await fetch("/api/" + url, {
    method: body ? "POST" : "GET",
    headers: {
      "Content-Type": "application/json",
      "X-MatchDesk": "1",
      ...(login ? { "X-Account": login } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const data = await res.json().catch(() => ({}));
  if (!res.ok)
    throw Object.assign(
      Error(
        data.message ||
          (res.status === 429 ? "操作频繁，请稍后重试" : "读取失败，请重试"),
      ),
      { status: res.status },
    );
  return data;
}
export async function excel(name, rows) {
  const { default: write } = await import("write-excel-file/browser");
  await write(rows).toFile(name + ".xlsx");
}
