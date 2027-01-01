<script setup>
import { computed, onMounted, ref } from "vue";
import QrcodeVue from "qrcode.vue";
import { api, show } from "./desk.js";
import StatusText from "./StatusText.vue";
const params = new URLSearchParams(location.search),
  channel = params.get("channel") || "";
const list = ref([]),
  now = ref(""),
  selected = ref(),
  ticket = ref(),
  size = ref(1),
  form = ref({}),
  passes = ref([]),
  view = ref("赛事报名"),
  key = ref(""),
  record = ref(),
  busy = ref(false),
  error = ref(""),
  act = ref(""),
  memo = ref(""),
  init = ref(false);
const fields = computed(
  () =>
    selected.value?.fields
      .split("；")
      .filter(Boolean)
      .map((s) => {
        const [label, opts] = s.split(":");
        return { label, opts: opts?.split("/") };
      }) || [],
);
function status(c) {
  return c.state !== "开放"
    ? c.state
    : c.opens > now.value
      ? "未开始"
      : c.closes <= now.value
        ? "已截止"
        : "开放";
}
function left(t) {
  return Math.min(selected.value.remaining, t.remaining);
}
const waiting = computed(() => ticket.value && left(ticket.value) < size.value);
function reset() {
  error.value = "";
  record.value = null;
  act.value = "";
  memo.value = "";
  ticket.value = null;
  selected.value = null;
  size.value = 1;
  form.value = {};
  window.scrollTo(0, 0);
}
async function load() {
  init.value = false;
  error.value = "";
  try {
    const res = await api("events?" + params);
    list.value = res.events;
    now.value = res.now;
    if (params.get("id") && list.value.length) select(list.value[0]);
  } catch {
    error.value = "未读到赛事，请核对链接及渠道状态";
  } finally {
    init.value = true;
  }
}
function select(c) {
  reset();
  selected.value = c;
  form.value.batch = Array.from(
    crypto.getRandomValues(new Uint8Array(18)),
    (x) => x.toString(16).padStart(2, "0"),
  ).join("");
  window.scrollTo(0, 0);
}
function tab(t) {
  reset();
  view.value = t;
  if (t === "赛事报名") load();
}
async function submit() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  const c = selected.value,
    t = ticket.value;
  try {
    const res = await api("command", {
      ...form.value,
      op: "报名",
      size: size.value,
      cid: c.id,
      rev: c.rev,
      tid: t.id,
      ticketRev: t.rev,
      channel,
      wait: waiting.value ? "是" : "否",
    });
    passes.value = res.passes;
    view.value = "我的参赛证";
    reset();
    key.value = "";
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
async function lookup(code) {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  key.value = code;
  record.value = null;
  act.value = "";
  try {
    record.value = await api("command", { op: "自查", passcode: code });
    window.scrollTo(0, 0);
  } catch (e) {
    error.value =
      e.status === 404 ? "未查到参赛证，请核对查询码后重试" : e.message;
  } finally {
    busy.value = false;
  }
}
async function change() {
  if (busy.value) return;
  busy.value = true;
  error.value = "";
  try {
    await api("command", {
      op: act.value,
      cid: record.value.cid,
      passcode: key.value,
      memo: memo.value,
    });
    busy.value = false;
    memo.value = "";
    await lookup(key.value);
  } catch (e) {
    error.value = e.message;
  } finally {
    busy.value = false;
  }
}
onMounted(load);
</script>
<template>
  <header class="topbar">
    <a class="brand" href="/">知华科技<span>比赛报名与成绩查询</span></a>
    <div class="spacer" />
    <a href="/admin.html">赛事管理</a>
  </header>
  <main class="player">
    <nav class="tabs">
      <button
        v-for="t in ['赛事报名', '我的参赛证']"
        :key="t"
        :class="{ chosen: t === view }"
        :disabled="busy"
        @click="tab(t)"
      >
        {{ t }}
      </button>
    </nav>
    <template v-if="view === '赛事报名'">
      <p v-if="!init">正在加载…</p>
      <template v-else-if="!selected"
        ><h1>选择赛事</h1>
        <p v-if="!list.length && !error">暂无公开赛事</p>
        <article v-for="c in list" :key="c.id" class="race">
          <div class="court" :class="c.cover">
            <svg
              viewBox="0 0 160 104"
              aria-hidden="true"
              fill="none"
              stroke="white"
              stroke-width="1.6"
            >
              <g v-if="c.cover === '球场'" transform="rotate(-20 80 52)">
                <rect x="10" y="14" width="140" height="76" />
                <path
                  d="M10 22H150M10 82H150M80 10V94M54 14V90M106 14V90M10 52H54M106 52H150"
                />
                <circle cx="118" cy="32" r="5" fill="#d7e969" stroke="none" />
              </g>
              <g v-else-if="c.cover === '跑道'" transform="rotate(-32 80 52)">
                <rect
                  v-for="i in 5"
                  :key="i"
                  :x="10 + i * 6"
                  :y="6 + i * 6"
                  :width="140 - i * 12"
                  :height="92 - i * 12"
                  :rx="46 - i * 6"
                />
              </g>
              <g v-else>
                <path
                  v-for="i in 12"
                  :key="i"
                  :d="'M0 ' + 10 * i + 'H160 M' + i * 14 + ' 0V104'"
                />
                <circle cx="84" cy="50" r="8" fill="white" />
                <circle cx="98" cy="70" r="8" fill="#222" />
              </g>
            </svg>
          </div>
          <div class="race-info">
            <StatusText :text="status(c)" />
            <h2>{{ c.title }}</h2>
            <p>{{ show(c, "starts") }} · {{ c.venue }}</p>
            <p>剩余 {{ c.remaining }} / {{ c.cap }} 人</p>
          </div>
          <button @click="select(c)">查看赛事</button>
        </article></template
      >
      <template v-else
        ><button v-if="!params.get('id')" class="link back" @click="reset">
          返回赛事列表
        </button>
        <h1>{{ selected.title }}</h1>
        <p>
          {{ selected.venue }} · {{ show(selected, "starts") }} 至
          {{ show(selected, "ends") }}
        </p>
        <section v-for="n in selected.notices" :key="n.created">
          <h3>{{ n.title }}</h3>
          <p>{{ n.body }}</p>
        </section>
        <section>
          <h2>报名须知</h2>
          <p>{{ selected.guide }}</p>
          <p>
            报名时段（北京时间）<br />{{ show(selected, "opens") }} 至
            {{ show(selected, "closes") }}
          </p>
          <p v-if="selected.source">报名渠道　{{ selected.source }}</p>
        </section>
        <form @submit.prevent="submit">
          <section>
            <h2>选择票档</h2>
            <p v-if="!selected.tickets.length">暂无票档</p>
            <label v-for="t in selected.tickets" :key="t.id" class="ticket"
              ><input
                v-model="ticket"
                type="radio"
                name="ticket"
                :value="t"
                :disabled="
                  status(selected) !== '开放' ||
                  t.state !== '开放' ||
                  (!left(t) && !selected.standby)
                "
              />{{ t.title }}<span class="spacer" />{{
                t.state === "暂停"
                  ? "暂停"
                  : !left(t) && selected.standby
                    ? "候补"
                    : "余 " + left(t) + " 人"
              }}<strong>¥{{ show(t, "fee") }}</strong></label
            >
          </section>
          <template v-if="ticket">
            <label
              >报名人数<select v-model="size">
                <option v-for="i in selected.perorder" :key="i" :value="i">
                  {{ i }}
                </option>
              </select></label
            >
            <section v-for="i in size" :key="i">
              <h2>参赛人 {{ i }}</h2>
              <div class="grid">
                <label
                  >姓名<input
                    v-model.trim="form['name' + (i - 1)]"
                    required
                    maxlength="40" /></label
                ><label
                  >手机<input
                    v-model.trim="form['phone' + (i - 1)]"
                    required
                    type="tel"
                    pattern="1[3-9][0-9]{9}"
                    maxlength="11"
                /></label>
                <label v-for="(f, j) in fields" :key="j"
                  >{{ f.label
                  }}<select
                    v-if="f.opts"
                    v-model="form['a' + (i - 1) + '_' + j]"
                    required
                  >
                    <option v-for="v in f.opts" :key="v">
                      {{ v }}
                    </option></select
                  ><input
                    v-else
                    v-model.trim="form['a' + (i - 1) + '_' + j]"
                    required
                    maxlength="80"
                /></label>
              </div>
            </section>
            <div class="bar">
              合计 ¥{{ ((size * ticket.fee) / 100).toFixed(2)
              }}<span class="spacer" /><button
                class="primary"
                :disabled="busy || (waiting && !selected.standby)"
              >
                {{
                  waiting
                    ? selected.standby
                      ? "申请候补"
                      : "名额不足"
                    : "提交报名"
                }}
              </button>
            </div></template
          >
        </form></template
      >
    </template>
    <template v-else>
      <template v-if="!record"
        ><h1>参赛证与成绩查询</h1>
        <section v-if="passes.length">
          <h2>报名已提交，请分别保存查询码</h2>
          <p>离开此页后需凭码查询，请勿公开。</p>
          <article v-for="p in passes" :key="p.id" class="entry">
            <button class="link" :disabled="busy" @click="lookup(p.passcode)">
              {{ p.title }} · #{{ p.id }}　查看参赛证
            </button>
            <p>{{ p.passcode }}</p>
          </article>
        </section>
        <form class="lookup" @submit.prevent="lookup(key)">
          <label
            >查询码<input v-model.trim="key" required maxlength="36" /></label
          ><button class="primary" :disabled="busy">查询</button>
        </form></template
      >
      <template v-else>
        <div class="bar">
          <button class="link" @click="reset">返回查询</button
          ><span class="spacer" /><button :disabled="busy" @click="lookup(key)">
            刷新
          </button>
        </div>
        <h1>{{ record.competition }}</h1>
        <p>{{ show(record, "starts") }} · {{ record.venue }}</p>
        <section class="pass">
          <div>
            <StatusText :text="record.state" />
            <h2>#{{ record.id }}　{{ record.title }}</h2>
            <p>{{ record.ticket }} · ¥{{ show(record, "fee") }}</p>
            <p v-if="record.position">本票档候补第 {{ record.position }} 位</p>
            <p v-if="record.pool">分组　{{ record.pool }}</p>
            <p v-if="record.state === '待缴费'">请联系主办方缴费</p>
            <p v-if="record.checked">签到　{{ show(record, "checked") }}</p>
          </div>
          <QrcodeVue
            v-if="record.state === '已缴费'"
            :value="'MD27:' + record.scan"
            :size="152"
            :margin="3"
          />
        </section>
        <section>
          <h2>我的成绩</h2>
          <p class="score">{{ record.score || "尚未发布" }}</p>
        </section>
        <section v-if="record.fixtures.length">
          <h2>我的赛程</h2>
          <article v-for="f in record.fixtures" :key="f.id" class="entry">
            <StatusText :text="f.state" />
            <p>{{ f.title }}</p>
            <strong>{{ f.duel }}　{{ show(f, "result") }}</strong>
            <p v-if="f.winner">胜方 #{{ f.winner }}</p>
          </article>
        </section>
        <section v-if="record.standings.length">
          <h2>循环积分榜</h2>
          <table>
            <thead>
              <tr>
                <th>分组</th>
                <th>参赛号</th>
                <th>胜场</th>
                <th>积分</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="s in record.standings" :key="s.id">
                <td>{{ s.pool }}</td>
                <td>{{ s.id }}</td>
                <td>{{ s.wins }}</td>
                <td>{{ s.points }}</td>
              </tr>
            </tbody>
          </table>
        </section>
        <section v-for="(n, index) in record.notices" :key="index">
          <h3>{{ n.title }}</h3>
          <p>{{ n.body }}</p>
        </section>
        <button
          v-if="
            record.state === '已缴费' && record.fee && record.refunds === '允许'
          "
          @click="act = '申请退款'"
        >
          申请退款
        </button>
        <button
          v-if="
            ['候补', '待缴费'].includes(record.state) ||
            (!record.fee && record.state === '已缴费')
          "
          @click="act = '撤销报名'"
        >
          撤销报名
        </button>
        <form v-if="act" @submit.prevent="change">
          <label v-if="act === '申请退款'"
            >退款原因<input v-model.trim="memo" maxlength="100" required
          /></label>
          <div class="bar">
            <button type="button" @click="act = ''">取消</button
            ><button class="primary" :disabled="busy">确认{{ act }}</button>
          </div>
        </form>
      </template></template
    >
    <p v-if="error" role="alert">
      {{ error }}
      <button v-if="view === '赛事报名' && !selected" @click="load">
        重试
      </button>
    </p>
    <footer class="app-footer">
      上海如静知华信息科技有限公司 ·
      <a href="https://www.zhuatech.cn/">知华科技</a>
    </footer>
  </main>
</template>
<style>
.player {
  max-width: 800px;
  padding: 66px 20px 32px;
  margin: auto;
  font-size: 14px;
  overflow-wrap: anywhere;
}
.player .app-footer {
  font-size: 12px;
}
.player h1,
.player h2,
.player p,
.player h3 {
  margin-bottom: 8px;
}
.player h3 {
  font-size: 14px;
  line-height: 20px;
  font-weight: 500;
}
.player p {
  color: #555;
}
.player p[role="alert"] {
  color: #d93026;
}
.tabs,
.ticket,
.race,
.lookup,
.pass {
  display: flex;
  gap: 16px;
  align-items: center;
}
.tabs {
  margin-bottom: 24px;
  border-bottom: 1px solid #dedede;
}
.tabs button {
  border: 0;
  height: 40px;
  padding: 0 4px;
}
.tabs .chosen {
  color: #0064c8;
  box-shadow: inset 0 -2px #0070cc;
}
.race,
.player section {
  border-top: 1px solid #e5e5e5;
  padding: 20px 0;
}
.court {
  width: 148px;
  flex: none;
  background: #106c63;
  line-height: 0;
}
.跑道 {
  background: #ac4d32;
}
.棋盘 {
  background: #91713e;
}
.race-info {
  flex: 1;
}
.race h2 {
  margin: 4px 0;
}
.race p {
  margin: 0;
  font-size: 12px;
}
.back,
.player form > label {
  margin-bottom: 16px;
}
.ticket {
  padding: 12px;
  border: 1px solid #ddd;
  margin-top: 8px;
  cursor: pointer;
  gap: 8px;
}
.player label.ticket input[type="radio"] {
  width: 16px;
  height: 16px;
  flex: none;
  margin: 0;
  accent-color: #0070cc;
}
.ticket:has(:checked) {
  border-color: #0070cc;
}
.ticket:has(:disabled) {
  color: #888;
}
.ticket strong {
  white-space: nowrap;
  min-width: 80px;
  text-align: right;
}
.entry {
  padding: 12px 0;
  border-bottom: 1px dashed #ddd;
}
.lookup {
  align-items: flex-end;
  margin-top: 20px;
}
.lookup label {
  flex: 1;
  margin: 0 !important;
}
.pass {
  justify-content: space-between;
}
.player .score {
  color: #0064c8;
  font-size: 20px;
}
.player td {
  white-space: normal;
}
.player strong {
  font-weight: 500;
}
@media (max-width: 720px) {
  .player {
    padding-inline: 12px;
  }
  .race {
    display: grid;
    grid-template-columns: 88px 1fr;
    gap: 8px 12px;
  }
  .court {
    width: 100%;
  }
  .race button {
    grid-column: 2;
    justify-self: start;
  }
  .pass {
    flex-wrap: wrap;
  }
  .player input:not([type="radio"]),
  .player select,
  .player button:not(.link) {
    height: 40px;
  }
  .ticket strong {
    white-space: nowrap;
    min-width: auto;
  }
  .player .grid {
    margin-bottom: 0;
  }
}
</style>
