<script setup>
import { ref, computed, nextTick, onMounted } from "vue";
import QrcodeVue from "qrcode.vue";
import RecordDrawer from "./RecordDrawer.vue";
import StatusText from "./StatusText.vue";
import Scanner from "./Scanner.vue";
import {
  api,
  titles,
  labels,
  states,
  cols,
  show,
  editors,
  options,
  roles,
  type,
  actions,
  excel,
} from "./desk.js";
const user = ref(null),
  login = ref("admin"),
  password = ref(""),
  ready = ref(false),
  busy = ref(false),
  loading = ref(false),
  error = ref(""),
  success = ref(""),
  menu = ref(false);
const kind = ref("赛事"),
  cid = ref(0),
  events = ref([]),
  rows = ref([]),
  total = ref(0),
  page = ref(1),
  q = ref(""),
  state = ref(""),
  applied = ref({}),
  detail = ref(),
  op = ref(""),
  data = ref({}),
  dialog = ref(),
  issue = ref(""),
  fileInfo = ref(""),
  preview = ref([]);
const admin = computed(() => user.value?.kind === "admin");
const referee = computed(() => admin.value || user.value?.kind === "referee");
const nav = computed(() =>
  Object.keys(titles).filter(
    (k) =>
      admin.value ||
      ["赛事", "选手", "赛程", "积分", "成绩", "公告"].includes(k),
  ),
);
const columns = computed(() => cols[kind.value].split(" "));
const event = computed(() => events.value.find((e) => e.id === cid.value));
const locked = computed(() =>
  ["已抽签", "已结束"].includes(event.value?.state),
);
const tools = computed(() =>
  (actions[kind.value] || "")
    .split(" ")
    .filter(
      (x) =>
        x &&
        !(locked.value && ["抽签", "扫码签到", "随机分组"].includes(x)) &&
        (admin.value ||
          x === "扫码签到" ||
          (referee.value && x === "导入成绩")),
    ),
);
const fields = computed(() =>
  (editors[op.value.replace("编辑", "新建")] || "").split(" ").filter(Boolean),
);
const url = computed(
  () =>
    location.origin +
    "/?id=" +
    cid.value +
    (kind.value === "渠道" ? "&channel=" + detail.value?.code : ""),
);
const first = computed(
  () =>
    ({
      选手: "姓名 / 参赛号",
      成绩: "姓名 / 参赛号",
      日报: "报名日期 / 票档",
      赛程: "轮次 / 场次",
      审计: "动作",
      员工: "账号",
      收支: "类型",
      积分: "参赛号",
    })[kind.value] || "名称 / 编号",
);
const message = computed(
  () =>
    ({
      抽签: "仅已签到选手参赛。抽签后关闭报名、检录和分组，无法重抽。单败采用全场混抽。",
      录分: "确认后立即判胜，比分锁定。",
      确认退款: "请先完成线下全额退款。确认后释放名额。",
      登记缴费: "请核对到账金额并填写收款凭据。",
      随机分组: "将重新分配全部已签到选手，覆盖现有组别。",
      更正成绩: "将替换选手当前可见的成绩，保留更正记录。",
      取消报名: "取消后释放名额，不能恢复。",
      新建账号: "账号仅可管理当前赛事。",
    })[op.value],
);
let serial = 0;
const rounds = computed(() => {
  if (
    kind.value !== "赛程" ||
    rows.value[0]?.mode !== "单败淘汰" ||
    total.value > 8 ||
    applied.value.q ||
    applied.value.state
  )
    return [];
  return Object.values(Object.groupBy(rows.value, (r) => r.stage));
});
function buttons(r) {
  const k = kind.value,
    s = r.state;
  if (k === "赛事") return admin.value ? ["办理", "编辑赛事"] : ["办理"];
  if (k === "赛程" && s === "待录分" && referee.value) return ["录分"];
  if (k === "选手" && locked.value && s !== "退款中") {
    if (!admin.value || ["已签到", "已退款", "已取消"].includes(s)) return [];
    return s === "已缴费" && r.fee ? ["确认退款"] : ["取消报名"];
  }
  if (k === "选手" && s === "已缴费")
    return [
      "手动签到",
      ...(admin.value ? [r.fee ? "确认退款" : "取消报名"] : []),
    ];
  if (!admin.value) return [];
  if (k === "选手")
    return (
      {
        待缴费: ["登记缴费", "取消报名"],
        退款中: ["确认退款", "驳回退款"],
        候补: ["候补转正", "取消报名"],
        已签到: ["手动分组"],
      }[s] || []
    );
  if (k === "员工") return [s === "启用" ? "停用账号" : "启用账号", "重置密码"];
  if (k === "渠道") return [s === "启用" ? "停用渠道" : "启用渠道"];
  if (k === "公告" && s === "已发布") return ["撤下公告"];
  if (k === "成绩" && r.score) return ["更正成绩"];
  return k === "票档" ? ["编辑票档"] : [];
}
async function get(path, body) {
  try {
    return await api(path, body, user.value?.login);
  } catch (e) {
    if (e.status === 401) clear();
    throw e;
  }
}
function clear() {
  serial++;
  user.value = null;
  rows.value = [];
  events.value = [];
  cid.value = 0;
  detail.value = null;
  kind.value = "赛事";
  op.value = "";
  menu.value = false;
  loading.value = false;
  dialog.value?.close();
  success.value = "";
  q.value = state.value = "";
  applied.value = {};
  page.value = 1;
}
async function start(restore = false) {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  try {
    user.value = await api(
      restore ? "session" : "login",
      restore ? null : { login: login.value, password: password.value },
    );
    password.value = "";
    await load();
  } catch (e) {
    if (!restore || e.status !== 401) error.value = e.message;
  } finally {
    ready.value = true;
    busy.value = false;
  }
}
async function logout() {
  try {
    await get("logout", {});
  } catch (e) {
    error.value = e.message;
  } finally {
    clear();
  }
}
onMounted(() => start(true));
function query(exp = false) {
  return (
    "page?" +
    new URLSearchParams({
      kind: kind.value,
      cid: cid.value,
      page: page.value,
      ...applied.value,
      export: exp,
    })
  );
}
async function load() {
  const token = ++serial;
  loading.value = true;
  error.value = "";
  try {
    if (kind.value === "赛事" || !events.value.length) {
      let result = await get("page?kind=赛事"),
        all = result.rows;
      for (
        let p = 2;
        all.length < result.total && p <= Math.ceil(result.total / 8);
        p++
      )
        all = all.concat((await get("page?kind=赛事&page=" + p)).rows);
      if (token !== serial) return;
      events.value = all;
      if (!event.value) cid.value = all[0]?.id || 0;
    }
    const res = await get(query());
    if (token !== serial) return;
    total.value = res.total;
    rows.value = res.rows;
    if (!res.rows.length && page.value > 1) {
      page.value = 1;
      return load();
    }
  } catch (e) {
    if (token === serial || e.status === 401) error.value = e.message;
  } finally {
    if (token === serial) loading.value = false;
  }
}
function search(reset = false) {
  if (reset) q.value = state.value = "";
  page.value = 1;
  applied.value = { q: q.value, state: state.value };
  success.value = "";
  load();
}
function go(k) {
  kind.value = k;
  menu.value = false;
  detail.value = null;
  search(true);
  window.scrollTo(0, 0);
}
async function open(action, r = {}) {
  if (action === "办理") {
    cid.value = r.id;
    go("选手");
    return;
  }
  if (kind.value === "赛事" && r.id) cid.value = r.id;
  issue.value = "";
  fileInfo.value = "";
  preview.value = [];
  op.value = action;
  data.value = {
    state: kind.value === "赛事" ? "草稿" : "开放",
    cap: 100,
    standby: 0,
    perorder: 1,
    cover: "球场",
    refunds: "允许",
    kind: "gate",
    mode: "单败淘汰",
    fee: 0,
    ...r,
  };
  if (r.fee != null) data.value.fee = show(r, "fee");
  if (action === "更正成绩") data.value.eid0 = r.id;
  await nextTick();
  dialog.value.showModal();
}
async function submit() {
  if (busy.value) return;
  busy.value = true;
  issue.value = "";
  try {
    const v = data.value,
      body = { op: op.value, cid: cid.value };
    for (const k of [...fields.value, "id", "rev", "eid0"])
      if (v[k] != null) body[k] = v[k];
    if (op.value === "登记缴费" || fields.value.includes("fee"))
      body.fee = Math.round(Number(v.fee) * 100);
    if (op.value === "导入成绩") {
      if (!preview.value.length) throw Error("请选择有效的成绩文件");
      body.size = preview.value.length;
      preview.value.forEach(([id, name, score], i) => {
        body["eid" + i] = id;
        body["name" + i] = name;
        body["score" + i] = score;
      });
    }
    const result = await get("command", body);
    if (op.value === "新建赛事") cid.value = result.id;
    success.value =
      op.value +
      "成功" +
      (op.value === "扫码签到" ? " · 参赛号 " + result.id : "");
    if (op.value === "抽签" && event.value) event.value.state = "已抽签";
    dialog.value.close();
    op.value = "";
    detail.value = null;
    await load();
  } catch (e) {
    issue.value = e.message;
    if (!user.value) error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function exportRows(template = false) {
  busy.value = true;
  try {
    const { rows: list } = await get(query(true));
    const keys = [
      "id",
      "title",
      ...columns.value.filter((k) => k !== "result"),
      ...(kind.value === "选手"
        ? ["answers", "checked", "score"]
        : kind.value === "赛程"
          ? ["hs", "vs"]
          : []),
    ];
    await excel(
      template ? "成绩模板" : titles[kind.value],
      template
        ? [
            ["参赛号", "姓名", "成绩"],
            ...list.filter((x) => !x.score).map((x) => [x.id, x.title, null]),
          ]
        : [
            keys.map((k) => labels[k]),
            ...list.map((x) => keys.map((k) => show(x, k))),
          ],
    );
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function readFile(e) {
  preview.value = [];
  issue.value = "";
  const f = e.target.files[0];
  if (!f) return;
  fileInfo.value = f.name + " · " + f.size + " B";
  try {
    if (f.size > 1024 * 1024) throw Error("请上传不超过 1 MB 的文件");
    const { readSheet } = await import("read-excel-file/browser");
    const [header, ...items] = await readSheet(f);
    if (
      header.join("|") !== "参赛号|姓名|成绩" ||
      !items.length ||
      items.length > 500 ||
      items.some((r) => r.length !== 3 || r.some((v) => v == null))
    )
      throw Error("请按模板填写 1–500 行完整成绩");
    preview.value = items;
  } catch (e) {
    issue.value = e.message;
  }
}
function inspect(r) {
  detail.value = r;
  if (kind.value === "赛事") cid.value = r.id;
}
</script>
<template>
  <header class="topbar">
    <button
      v-if="user"
      class="menu-toggle"
      aria-label="菜单"
      @click="menu = !menu"
    >
      <i class="next-icon next-icon-menu next-medium" /></button
    ><a href="/" class="brand">知华科技<span>比赛报名与成绩查询</span></a
    ><small>MatchDesk</small>
    <div class="spacer" />
    <template v-if="user"
      ><span class="account">{{ user.label }} · {{ roles[user.kind] }}</span
      ><button class="link" :disabled="busy" @click="logout">
        退出
      </button></template
    >
  </header>
  <main v-if="!user" class="login-page">
    <form v-if="ready" class="login-content" @submit.prevent="start()">
      <h1>赛事管理登录</h1>
      <label
        >账号<input v-model="login" autocomplete="username" required /></label
      ><label
        >密码<input
          v-model="password"
          type="password"
          autocomplete="current-password"
          required
      /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy">登录</button
      ><a href="/">选手报名与查询</a>
    </form>
  </main>
  <template v-else>
    <div v-if="menu" class="shade" @click="menu = false" />
    <nav class="sidebar" :class="{ open: menu }">
      <h2>赛事工作台</h2>
      <button
        v-for="k in nav"
        :key="k"
        :disabled="busy || (!cid && !['赛事', '审计'].includes(k))"
        :class="{ active: k === kind }"
        @click="go(k)"
      >
        {{ titles[k] }}</button
      ><a href="/">选手入口</a>
    </nav>
    <main class="workspace">
      <div class="breadcrumb">
        <button class="link" @click="go('赛事')">赛事工作台</button> /
        {{ titles[kind] }}
      </div>
      <div class="heading">
        <h1>{{ titles[kind] }}</h1>
        <div class="action-bar">
          <button
            v-for="(a, i) in tools"
            :key="a"
            :class="{ primary: !i }"
            :disabled="busy || loading"
            @click="open(a)"
          >
            {{ a }}
          </button>
        </div>
      </div>
      <form class="filters" @submit.prevent="search()">
        <select
          v-if="!['赛事', '审计'].includes(kind)"
          v-model="cid"
          class="event-choice"
          aria-label="当前赛事"
          @change="go(kind)"
        >
          <option v-for="e in events" :key="e.id" :value="e.id">
            {{ e.title }} #{{ e.id }}
          </option>
        </select>
        <input
          v-model.trim="q"
          aria-label="关键词"
          :placeholder="
            kind === '选手' ? '姓名、参赛号、手机、组别或渠道' : '名称或编号'
          "
        />
        <select v-if="states[kind]" v-model="state" aria-label="状态">
          <option value="">全部状态</option>
          <option v-for="s in states[kind]" :key="s">{{ s }}</option>
        </select>
        <button class="primary">查询</button
        ><button type="button" @click="search(true)">重置</button
        ><span class="spacer" />
        <button
          v-if="kind === '成绩' && admin"
          type="button"
          :disabled="busy"
          @click="exportRows(true)"
        >
          下载模板
        </button>
        <button
          v-if="admin"
          type="button"
          :disabled="busy || loading"
          @click="exportRows()"
        >
          导出 Excel
        </button>
      </form>
      <p v-if="success" role="status">{{ success }}</p>
      <p v-if="error" role="alert">
        {{ error }} <button class="link" @click="load">重试</button>
      </p>
      <p v-else-if="loading" class="loading">正在加载…</p>
      <p v-else-if="!rows.length" class="empty">
        {{ applied.q || applied.state ? "没有匹配记录" : "暂无记录" }}
        <button
          v-if="applied.q || applied.state"
          class="link"
          @click="search(true)"
        >
          重置条件
        </button>
      </p>
      <template v-else>
        <section v-if="rounds.length > 1" class="bracket" aria-label="晋级图">
          <div v-for="stage in rounds" :key="stage[0].stage">
            <h3>
              {{ stage.length === 1 ? "决赛" : "第 " + stage[0].stage + " 轮" }}
            </h3>
            <div class="tree">
              <button
                v-for="m in stage"
                :key="m.id"
                :aria-label="'场次 ' + m.id"
                @click="inspect(m)"
              >
                <span
                  v-for="side in ['home', 'away']"
                  :key="side"
                  :class="{ winner: m.winner && m.winner === m[side] }"
                >
                  {{
                    m[side]
                      ? "#" + m[side]
                      : m.state === "轮空"
                        ? "轮空"
                        : "待定"
                  }}<b>{{ side === "home" ? m.hs : m.vs }}</b>
                </span>
              </button>
            </div>
          </div>
        </section>
        <div class="desktop-record-table">
          <table>
            <thead>
              <tr>
                <th>{{ first }}</th>
                <th
                  v-for="k in columns"
                  :key="k"
                  :class="{
                    number: ['amount', 'gross', 'returned', 'fee'].includes(k),
                  }"
                >
                  {{ labels[k] }}
                </th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="r in rows" :key="r.id">
                <td>
                  <button class="link name" @click="inspect(r)">
                    {{ r.title }}</button
                  ><span v-if="kind !== '积分'" class="code-line"
                    >#{{ r.id }}</span
                  >
                </td>
                <td
                  v-for="k in columns"
                  :key="k"
                  :class="{
                    number: ['amount', 'gross', 'returned', 'fee'].includes(k),
                  }"
                >
                  <StatusText v-if="k === 'state'" :text="r.state" /><template
                    v-else
                    >{{ show(r, k) }}</template
                  >
                </td>
                <td>
                  <div class="row-actions">
                    <button
                      v-for="a in buttons(r)"
                      :key="a"
                      class="link"
                      @click="open(a, r)"
                    >
                      {{ a }}</button
                    ><button
                      v-if="!buttons(r).length"
                      class="link"
                      @click="inspect(r)"
                    >
                      详情
                    </button>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="mobile-record-list">
          <article v-for="r in rows" :key="r.id">
            <div class="mobile-record-heading">
              <button class="name link" @click="inspect(r)">
                {{ r.title }}</button
              ><span class="spacer" /><StatusText
                v-if="r.state"
                :text="r.state"
              />
            </div>
            <p v-if="kind === '赛程'" class="match-line">
              <span>{{ r.duel }}</span
              ><span v-if="r.hs != null">{{ show(r, "result") }}</span
              ><span v-if="r.winner">胜方 #{{ r.winner }}</span>
            </p>
            <p v-else>
              #{{ r.id }}　{{
                columns
                  .filter((k) => k !== "state")
                  .slice(0, 4)
                  .map((k) => labels[k] + " " + show(r, k))
                  .join(" · ")
              }}
            </p>
            <div class="row-actions">
              <button class="link" @click="inspect(r)">详情</button
              ><button
                v-for="a in buttons(r)"
                :key="a"
                class="link"
                @click="open(a, r)"
              >
                {{ a }}
              </button>
            </div>
          </article>
        </div>
        <div class="pager">
          共 {{ total }} 条<button
            :disabled="page <= 1"
            @click="
              page--;
              load();
            "
          >
            上一页</button
          >{{ page }} / {{ Math.ceil(total / 8)
          }}<button
            :disabled="page * 8 >= total"
            @click="
              page++;
              load();
            "
          >
            下一页
          </button>
        </div>
      </template>
      <footer class="app-footer">
        上海如静知华信息科技有限公司 ·
        <a href="https://www.zhuatech.cn/">知华科技</a>
      </footer>
    </main>
    <RecordDrawer v-if="detail" :title="detail.title" @close="detail = null">
      <div class="detail-meta">{{ titles[kind] }}　#{{ detail.id }}</div>
      <div class="action-bar">
        <button v-for="a in buttons(detail)" :key="a" @click="open(a, detail)">
          {{ a }}
        </button>
      </div>
      <div
        v-if="
          (kind === '赛事' && detail.state !== '草稿') ||
          (kind === '渠道' && detail.state === '启用')
        "
        class="share"
      >
        <QrcodeVue :value="url" :size="144" :margin="3" /><a :href="url">{{
          url
        }}</a>
      </div>
      <div class="details-grid">
        <template
          v-for="k in Object.keys(detail).filter(
            (k) => labels[k] && k !== 'code',
          )"
          :key="k"
          ><div class="muted">{{ labels[k] }}</div>
          <div>{{ show(detail, k) }}</div></template
        >
      </div></RecordDrawer
    >
    <dialog
      ref="dialog"
      class="editor"
      @cancel="busy ? $event.preventDefault() : (op = '')"
      @close="op = ''"
    >
      <form @submit.prevent="submit">
        <h2>{{ op }}</h2>
        <div class="editor-body">
          <p v-if="data.id" class="context">
            {{ data.title }}　#{{ data.id }}　{{
              data.duel || data.score || ""
            }}
            {{ data.fee > 0 && kind === "选手" ? "¥" + data.fee : "" }}
          </p>
          <p v-if="message" class="context">{{ message }}</p>
          <Scanner v-if="op === '扫码签到'" @read="data.scan = $event" />
          <template v-if="op === '导入成绩'"
            ><label
              ><span>成绩表 (.xlsx)</span
              ><input type="file" accept=".xlsx" required @change="readFile"
            /></label>
            <p>{{ fileInfo }}　{{ preview.length }} 条</p>
            <table>
              <tbody>
                <tr v-for="(line, i) in preview" :key="i">
                  <td v-for="(v, j) in line" :key="j">{{ v }}</td>
                </tr>
              </tbody>
            </table></template
          >
          <label v-for="k in fields" :key="k"
            ><span
              >{{ labels[k]
              }}{{ type(k) === "datetime-local" ? "（北京时间）" : "" }}</span
            >
            <select
              v-if="k === 'state' || options[k]"
              v-model="data[k]"
              required
            >
              <option
                v-for="v in options[k] || states[kind]"
                :key="v"
                :value="v"
              >
                {{ roles[v] || v }}
              </option>
            </select>
            <textarea
              v-else-if="['guide', 'fields', 'body'].includes(k)"
              v-model.trim="data[k]"
              :required="k !== 'fields'"
              :placeholder="k === 'fields' ? '学校；年级:初一/初二；队名' : ''"
              rows="3" />
            <input
              v-else
              v-model="data[k]"
              required
              :type="type(k)"
              :step="k === 'fee' ? '0.01' : undefined"
              :min="type(k) === 'number' ? 0 : undefined"
              :readonly="k === 'fee' && op === '登记缴费'"
              :autocomplete="k === 'password' ? 'new-password' : 'off'"
          /></label>
        </div>
        <p v-if="issue" role="alert">{{ issue }}</p>
        <div class="bar">
          <button type="button" :disabled="busy" @click="dialog.close()">
            取消</button
          ><button class="primary" :disabled="busy">
            {{ busy ? "提交中…" : "确认提交" }}
          </button>
        </div>
      </form>
    </dialog></template
  >
</template>
