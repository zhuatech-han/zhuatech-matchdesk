package cn.zhuatech.matchdesk;

import static cn.zhuatech.matchdesk.Rules.*;

import java.security.SecureRandom;
import java.time.*;
import java.time.format.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Book {
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final SecureRandom random = new SecureRandom();
  static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm").withResolverStyle(ResolverStyle.STRICT);
  static final String LIVE = "state not in ('已取消','已退款','候补')";
  static final String GAMES =
      "select id,cid,mode,pool,stage,slot,concat(if(pool='', '全场',pool),' · 第',stage,'轮 / ',slot,'场') title,concat(coalesce(home,'待定'),' 对 ',if(state='轮空','轮空',coalesce(away,'待定'))) duel,home,away,hs,vs,winner,state from fixture";
  static final String STANDINGS =
      "select e.id,concat('选手 ',e.id) title,e.pool,count(f.winner) played,sum(if(f.winner=e.id,1,0)) wins,sum(if(f.winner=e.id,3,0)) points,coalesce(sum(if(f.home=e.id,f.hs-f.vs,f.vs-f.hs)),0) diff from entrant e join fixture f on (e.id=f.home or e.id=f.away) and f.mode='分组循环' where e.cid=? group by e.id,e.pool";

  Book(JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.db = db;
    this.encoder = encoder;
  }

  void audit(String actor, String event, String target, String result) {
    db.update(
        "insert into audit(actor,event,target,result,created) values(?,?,?,?,?)",
        actor,
        event,
        target,
        result,
        now());
  }

  User active(User u, boolean lock) {
    if (u == null
        || db.queryForList(
                "select id from account where id=? and enabled=1 and revision=?"
                    + (lock ? " for share" : ""),
                u.id(),
                u.revision())
            .isEmpty()) throw new Problem(401, "登录已失效");
    return u;
  }

  int scopeId(User u) {
    return db.queryForObject("select scope from account where id=?", Integer.class, u.id());
  }

  void scope(User u, int cid) {
    u.require(u.admin() || scopeId(u) == cid);
  }

  static Map<String, Object> one(List<Map<String, Object>> list) {
    if (list.isEmpty()) throw new Problem(404, "未找到对应记录");
    return list.getFirst();
  }

  static int n(Map<String, Object> row, String k) {
    return ((Number) row.get(k)).intValue();
  }

  static void check(boolean ok, String msg) {
    if (!ok) throw new Problem(409, msg);
  }

  static int number(Map<String, String> d, String k, int min, int max) {
    String v = field(d, k, 9);
    if (!v.matches("[0-9]+")) throw new Problem("应填写整数");
    int i = Integer.parseInt(v);
    if (i < min || i > max) throw new Problem("数值范围 " + min + " 至 " + max);
    return i;
  }

  static String option(Map<String, String> d, String k, String... values) {
    String v = field(d, k, 16);
    if (!List.of(values).contains(v)) throw new Problem("选项无效");
    return v;
  }

  static String date(Map<String, String> d, String k) {
    return LocalDateTime.parse(field(d, k, 16), TIME).format(TIME);
  }

  static void version(Map<String, Object> row, Map<String, String> d) {
    check(n(row, "rev") == id(d, "rev"), "记录有变化，请刷新后重试");
  }

  int count(String sql, Object... args) {
    return db.queryForObject("select count(*) from " + sql, Integer.class, args);
  }

  int used(Object cid, int tid) {
    return count("entrant where cid=? and (?=0 or tid=?) and " + LIVE, cid, tid, tid);
  }

  int last() {
    return db.queryForObject("select last_insert_id()", Integer.class);
  }

  static String uuid() {
    return UUID.randomUUID().toString();
  }

  static String fields(String raw) {
    if (raw.isBlank()) return "";
    var parts = raw.split("；", -1);
    check(parts.length <= 5 && raw.length() <= 500, "至多五个字段");
    var keys = new HashSet<String>();
    for (String p : parts) {
      var pair = p.split(":", -1);
      check(
          pair.length <= 2
              && p.length() <= 90
              && !pair[0].isBlank()
              && keys.add(pair[0])
              && !p.matches("(?s).*[\\p{Cntrl}＝].*"),
          "自定义字段为空、过长或重复");
      if (pair.length == 2)
        for (String choice : pair[1].split("/", -1)) check(!choice.isBlank(), "选项不能为空");
    }
    return raw;
  }

  @Transactional
  public Object command(User u, String op, Map<String, String> d) {
    String who = u == null ? "选手" : active(u, true).login();
    boolean admin = u != null && u.admin();
    if (op.equals("自查")) {
      var row =
          one(
              db.queryForList(
                  "select e.id,e.cid,e.title,e.fee,e.state,e.scan,e.pool,e.score,e.checked,t.title ticket,c.title competition,c.refunds,c.venue,c.starts from entrant e join ticket t on t.id=e.tid join contest c on c.id=e.cid where passcode=?",
                  field(d, "passcode", 36)));
      Object eid = row.get("id"), cid = row.get("cid");
      row.put(
          "fixtures",
          db.queryForList(
              GAMES + " where cid=? and (home=? or away=?) order by stage", cid, eid, eid));
      row.put(
          "standings", db.queryForList(STANDINGS + " order by e.pool,points desc,diff desc", cid));
      row.put(
          "notices",
          db.queryForList(
              "select title,body from notice where cid=? and state='已发布' order by id desc", cid));
      if ("候补".equals(row.get("state")))
        row.put(
            "position",
            count(
                "entrant where cid=? and tid=(select tid from entrant where id=?) and id<=? and state='候补'",
                cid,
                eid,
                eid));
      return row;
    }
    if (op.equals("新建赛事")) {
      u.require(admin);
      int cid = saveEvent(d, 0, null);
      audit(who, op, "赛事 " + cid, "成功");
      return Map.of("id", cid);
    }
    if (Set.of("停用账号", "启用账号", "重置密码").contains(op)) {
      u.require(admin);
      int aid = id(d, "id");
      String pass = op.equals("重置密码") ? encoder.encode(password(d.get("password"))) : null;
      check(
          db.update(
                  "update account set enabled=if(? is null,?,enabled),passhash=coalesce(?,passhash),revision=revision+1 where id=? and revision=? and kind<>'admin'",
                  pass,
                  op.equals("启用账号"),
                  pass,
                  aid,
                  id(d, "rev"))
              == 1,
          "账号状态已变化");
      audit(who, op, "账号 " + aid, "成功");
      return Map.of("id", aid);
    }
    int cid = id(d, "cid");
    if (u != null) scope(u, cid);
    var c = one(db.queryForList("select * from contest where id=? for update", cid));
    if (op.equals("报名")) return register(c, d);
    int key = d.containsKey("id") ? id(d, "id") : 0;
    String target = "赛事 " + cid;
    boolean drawn = count("fixture where cid=?", cid) > 0;
    if (u != null && !admin)
      u.require(
          op.equals("扫码签到")
              || op.equals("手动签到")
              || u.kind().equals("referee") && Set.of("录分", "导入成绩").contains(op));
    switch (op) {
      case "编辑赛事" -> saveEvent(d, cid, c);
      case "新建账号" -> {
        String login = field(d, "login", 32);
        check(login.matches("[a-zA-Z][a-zA-Z0-9_]{2,31}"), "账号须以字母开头，3–32 位");
        db.update(
            "insert into account(login,label,kind,scope,passhash,created) values(?,?,?,?,?,?)",
            login,
            field(d, "label", 40),
            option(d, "kind", "referee", "gate"),
            cid,
            encoder.encode(password(d.get("password"))),
            now());
        key = last();
      }
      case "新建票档", "编辑票档" -> {
        String title = field(d, "title", 48), state = option(d, "state", "开放", "暂停");
        int cap = number(d, "cap", 1, 10000), fee = number(d, "fee", 0, 99999999);
        if (op.equals("新建票档")) {
          db.update(
              "insert into ticket(cid,title,fee,cap,state) values(?,?,?,?,?)",
              cid,
              title,
              fee,
              cap,
              state);
          key = last();
        } else {
          check(key > 0 && cap >= used(cid, key), "票档上限低于已占名额");
          check(
              db.update(
                      "update ticket set title=?,fee=?,cap=?,state=?,rev=rev+1 where id=? and cid=? and rev=?",
                      title,
                      fee,
                      cap,
                      state,
                      key,
                      cid,
                      id(d, "rev"))
                  == 1,
              "票档有变化");
        }
      }
      case "新增渠道" -> {
        db.update(
            "insert into channel(cid,title,code,state) values(?,?,?,'启用')",
            cid,
            field(d, "title", 48),
            uuid());
        key = last();
      }
      case "发布公告" -> {
        db.update(
            "insert into notice(cid,title,body,state,created) values(?,?,?,'已发布',?)",
            cid,
            field(d, "title", 60),
            field(d, "body", 800),
            now());
        key = last();
      }
      case "撤下公告" ->
          check(
              db.update(
                      "update notice set state='已撤下' where cid=? and id=? and state='已发布'",
                      cid,
                      key)
                  == 1,
              "公告已变化");
      case "停用渠道", "启用渠道" ->
          check(
              db.update(
                      "update channel set state=? where cid=? and id=? and state<>?",
                      op.substring(0, 2),
                      cid,
                      key,
                      op.substring(0, 2))
                  == 1,
              "渠道已变化");
      case "随机分组", "手动分组", "抽签" -> {
        check(!drawn, "已抽签，分组已锁定");
        var players =
            db.queryForList(
                "select id,pool from entrant where cid=? and state='已签到' order by id", cid);
        Collections.shuffle(players, random);
        if (op.equals("手动分组")) {
          check(
              db.update(
                      "update entrant set pool=?,rev=rev+1 where id=? and cid=? and state='已签到' and rev=?",
                      field(d, "pool", 20),
                      key,
                      cid,
                      id(d, "rev"))
                  == 1,
              "请刷新选手状态");
        } else if (op.equals("随机分组")) {
          int groups = number(d, "groups", 1, Math.min(players.size(), 100));
          int i = 0;
          for (var p : players)
            db.update(
                "update entrant set pool=?,rev=rev+1 where id=?",
                "第" + (i++ % groups + 1) + "组",
                p.get("id"));
          target += " 分为 " + groups + " 组";
        } else {
          check(players.size() >= 2 && players.size() <= 1024, "抽签需 2–1024 名已签到选手");
          draw(cid, players, option(d, "mode", "单败淘汰", "分组循环"));
          db.update("update contest set state='已抽签',rev=rev+1 where id=?", cid);
        }
      }
      case "录分" -> {
        int a = number(d, "hs", 0, 999), b = number(d, "vs", 0, 999);
        scoreGame(cid, key, a, b);
        target += " " + a + " 比 " + b;
      }
      case "导入成绩", "更正成绩" -> {
        int size = op.equals("更正成绩") ? 1 : number(d, "size", 1, 500);
        for (int i = 0; i < size; i++) {
          int eid = id(d, "eid" + i);
          String score = field(d, "score" + i, 60);
          var p =
              one(
                  db.queryForList(
                      "select score,rev,title from entrant where id=? and cid=? and state='已签到'",
                      eid,
                      cid));
          String prior = (String) p.get("score");
          boolean correction = op.equals("更正成绩");
          check(
              correction
                  ? !prior.isEmpty() && !prior.equals(score)
                  : prior.isEmpty() && p.get("title").equals(field(d, "name" + i, 40)),
              "第 " + (i + 1) + " 行姓名或原成绩不符，整批未写入");
          if (correction) version(p, d);
          db.update("update entrant set score=?,rev=rev+1 where id=?", score, eid);
          db.update(
              "insert into change_log(cid,eid,actor,prior,score,memo,created) values(?,?,?,?,?,?,?)",
              cid,
              eid,
              who,
              prior,
              score,
              correction ? field(d, "memo", 100) : "首次导入",
              now());
        }
        target += " 共 " + size + " 条";
      }
      case "登记缴费", "申请退款", "驳回退款", "确认退款", "手动签到", "扫码签到", "撤销报名", "取消报名", "候补转正" ->
          key = transition(c, op, d, who, drawn);
      default -> throw new Problem("未知操作");
    }
    audit(who, op, target + (key > 0 ? " / " + key : ""), "成功");
    return Map.of("id", key);
  }

  int saveEvent(Map<String, String> d, int cid, Map<String, Object> c) {
    String start = date(d, "starts"),
        end = date(d, "ends"),
        open = date(d, "opens"),
        close = date(d, "closes");
    check(
        start.compareTo(end) < 0 && open.compareTo(close) < 0 && close.compareTo(end) <= 0,
        "请核对比赛和报名起止时间");
    int cap = number(d, "cap", 1, 10000), per = number(d, "perorder", 1, Math.min(20, cap));
    String fields = fields(Objects.toString(d.get("fields"), "")),
        state = option(d, "state", "草稿", "开放", "暂停", "已结束", "已抽签");
    if (cid > 0) {
      version(c, d);
      check(cap >= used(cid, 0), "赛事上限低于已占名额");
      if (count("entrant where cid=?", cid) > 0)
        check(fields.equals(c.get("fields")) && !state.equals("草稿"), "已有报名，不可修改字段或转为草稿");
    }
    boolean drawn = cid > 0 && count("fixture where cid=?", cid) > 0;
    check(drawn ? Set.of("已抽签", "已结束").contains(state) : !state.equals("已抽签"), "请核对抽签状态");
    String sql =
        "title=?,venue=?,starts=?,ends=?,opens=?,closes=?,cap=?,perorder=?,fields=?,guide=?,refunds=?,standby=?,cover=?,state=?";
    db.update(
        cid == 0
            ? "insert into contest set " + sql
            : "update contest set " + sql + ",rev=rev+1 where id=" + cid,
        field(d, "title", 80),
        field(d, "venue", 80),
        start,
        end,
        open,
        close,
        cap,
        per,
        fields,
        field(d, "guide", 800),
        option(d, "refunds", "允许", "关闭"),
        number(d, "standby", 0, 1000),
        option(d, "cover", "球场", "跑道", "棋盘"),
        state);
    return cid == 0 ? last() : cid;
  }

  Object register(Map<String, Object> c, Map<String, String> d) {
    int cid = n(c, "id"), tid = id(d, "tid"), size = number(d, "size", 1, n(c, "perorder"));
    String batch = field(d, "batch", 36);
    check(batch.matches("[a-f0-9-]{36}"), "请求号无效");
    check(count("entrant where batch=?", batch) == 0, "请勿重复提交，核对原报名");
    version(c, d);
    String time = now().format(TIME);
    check(
        "开放".equals(c.get("state"))
            && time.compareTo((String) c.get("opens")) >= 0
            && time.compareTo((String) c.get("closes")) < 0,
        "当前不在报名开放期");
    var t =
        one(db.queryForList("select * from ticket where cid=? and id=? and state='开放'", cid, tid));
    check(id(d, "ticketRev") == n(t, "rev"), "票档已更新，请重新选择");
    boolean wait = "是".equals(d.get("wait"));
    boolean full = size + used(cid, tid) > n(t, "cap") || size + used(cid, 0) > n(c, "cap");
    check(wait == full, full ? "剩余名额不足" : "尚有名额，请直接报名");
    if (wait)
      check(size + count("entrant where cid=? and state='候补'", cid) <= n(c, "standby"), "候补名额不足");
    Object source = null;
    if (!Objects.toString(d.get("channel"), "").isBlank())
      source =
          one(db.queryForList(
                  "select id from channel where cid=? and code=? and state='启用'",
                  cid,
                  field(d, "channel", 36)))
              .get("id");
    List<Object> result = new ArrayList<>();
    for (int i = 0; i < size; i++) {
      String phone = field(d, "phone" + i, 11), name = field(d, "name" + i, 40);
      check(phone.matches("1[3-9][0-9]{9}"), "第 " + (i + 1) + " 位手机号无效");
      var values = new StringJoiner("；");
      int j = 0;
      for (String f : c.get("fields").toString().split("；"))
        if (!f.isEmpty()) {
          var pair = f.split(":");
          String value = field(d, "a" + i + "_" + j++, 80);
          check(
              !value.contains("；")
                  && (pair.length == 1 || Arrays.asList(pair[1].split("/")).contains(value)),
              "自定义字段值无效");
          values.add(pair[0] + "＝" + value);
        }
      String pass = uuid();
      int fee = n(t, "fee");
      db.update(
          "insert into entrant(cid,tid,sourceid,batch,passcode,scan,title,phone,answers,fee,state,created) values(?,?,?,?,?,?,?,?,?,?,?,?)",
          cid,
          tid,
          source,
          batch,
          pass,
          uuid(),
          name,
          phone,
          values.toString(),
          fee,
          wait ? "候补" : fee == 0 ? "已缴费" : "待缴费",
          now());
      result.add(Map.of("id", last(), "title", name, "passcode", pass));
    }
    audit("选手", wait ? "候补" : "报名", "赛事 " + cid + " / " + size + " 人", "成功");
    return Map.of("passes", result);
  }

  int transition(
      Map<String, Object> c, String op, Map<String, String> d, String who, boolean drawn) {
    int cid = n(c, "id");
    boolean self = op.equals("申请退款") || op.equals("撤销报名"), scan = op.equals("扫码签到");
    String k = self ? "passcode" : scan ? "scan" : "id";
    var p =
        one(
            db.queryForList(
                "select * from entrant where cid=? and " + k + "=?", cid, field(d, k, 36)));
    if (!self && !scan) version(p, d);
    int eid = n(p, "id"), tid = n(p, "tid"), fee = n(p, "fee");
    String state = p.get("state").toString(), next = "", memo = "";
    Integer amount = null;
    switch (op) {
      case "登记缴费" -> {
        check(!drawn && state.equals("待缴费") && number(d, "fee", 1, 99999999) == fee, "应收金额或状态不符");
        next = "已缴费";
        amount = fee;
        memo = field(d, "memo", 100);
      }
      case "申请退款" -> {
        check(state.equals("已缴费") && fee > 0 && "允许".equals(c.get("refunds")), "不符合退款条件");
        next = "退款中";
        memo = field(d, "memo", 100);
        amount = 0;
      }
      case "驳回退款" -> {
        check(state.equals("退款中"), "无退款申请");
        next = "已缴费";
        memo = field(d, "memo", 100);
        amount = 0;
      }
      case "确认退款" -> {
        check(Set.of("退款中", "已缴费").contains(state) && fee > 0, "仅可退已缴费未签到记录");
        next = "已退款";
        memo = field(d, "memo", 100);
        amount = -fee;
      }
      case "撤销报名", "取消报名" -> {
        check(Set.of("候补", "待缴费").contains(state) || state.equals("已缴费") && fee == 0, "请改走退款流程");
        next = "已取消";
      }
      case "候补转正" -> {
        var t =
            one(
                db.queryForList(
                    "select * from ticket where cid=? and id=? and state='开放'", cid, tid));
        check(
            !drawn
                && "开放".equals(c.get("state"))
                && state.equals("候补")
                && used(cid, tid) < n(t, "cap")
                && used(cid, 0) < n(c, "cap")
                && count("entrant where cid=? and tid=? and state='候补' and id<?", cid, tid, eid)
                    == 0,
            "仅可按票档顺序转正，需有余位且未抽签");
        next = fee == 0 ? "已缴费" : "待缴费";
      }
      default -> {
        check(!drawn && !c.get("state").equals("已结束") && state.equals("已缴费"), "尚未缴费、已核验或赛事已锁定");
        next = "已签到";
      }
    }
    db.update(
        "update entrant set state=?,rev=rev+1,checked=? where id=?",
        next,
        next.equals("已签到") ? now() : null,
        eid);
    if (amount != null)
      db.update(
          "insert into ledger(cid,eid,actor,title,amount,memo,created) values(?,?,?,?,?,?,?)",
          cid,
          eid,
          who,
          op,
          amount,
          memo,
          now());
    return eid;
  }

  static int bracket(int size) {
    return Integer.highestOneBit(size - 1) * 2;
  }

  void draw(int cid, List<Map<String, Object>> players, String mode) {
    if (mode.equals("分组循环")) {
      Map<String, List<Integer>> groups = new TreeMap<>();
      for (var p : players)
        groups.computeIfAbsent(p.get("pool").toString(), k -> new ArrayList<>()).add(n(p, "id"));
      for (var pair : groups.entrySet()) {
        var ids = pair.getValue();
        check(
            !pair.getKey().isBlank() && ids.size() >= 2 && ids.size() <= 16, "循环赛每组需 2–16 人并填写组名");
        if (ids.size() % 2 != 0) ids.add(null);
        for (int stage = 1; stage < ids.size(); stage++) {
          for (int i = 0; i < ids.size() / 2; i++) {
            Integer a = ids.get(i), b = ids.get(ids.size() - 1 - i);
            if (a != null && b != null) create(cid, mode, pair.getKey(), stage, i + 1, a, b, "待录分");
          }
          Collections.rotate(ids.subList(1, ids.size()), 1);
        }
      }
      return;
    }
    int size = bracket(players.size()), byes = size - players.size(), j = 0;
    for (int stage = 1, slots = size / 2; slots > 0; stage++, slots /= 2) {
      for (int slot = 1; slot <= slots; slot++) {
        if (stage > 1) create(cid, mode, "", stage, slot, null, null, "待晋级");
        else {
          int a = n(players.get(j++), "id");
          Integer b = slot <= byes ? null : n(players.get(j++), "id");
          create(cid, mode, "", stage, slot, a, b, b == null ? "轮空" : "待录分");
        }
      }
    }
    for (int i = 1; i <= byes; i++) advance(cid, 1, i, n(players.get(i - 1), "id"));
  }

  void create(
      int cid, String mode, String pool, int stage, int slot, Integer a, Integer b, String state) {
    db.update(
        "insert into fixture(cid,mode,pool,stage,slot,home,away,state,winner) values(?,?,?,?,?,?,?,?,?)",
        cid,
        mode,
        pool,
        stage,
        slot,
        a,
        b,
        state,
        state.equals("轮空") ? a : null);
  }

  void advance(int cid, int stage, int slot, int winner) {
    String side = slot % 2 == 1 ? "home" : "away", other = side.equals("home") ? "away" : "home";
    db.update(
        "update fixture set "
            + side
            + "=?,state=if("
            + other
            + " is null,'待晋级','待录分') where cid=? and stage=? and slot=? and "
            + side
            + " is null",
        winner,
        cid,
        stage + 1,
        (slot + 1) / 2);
  }

  void scoreGame(int cid, int id, int a, int b) {
    var f = one(db.queryForList("select * from fixture where id=? and cid=?", id, cid));
    check(f.get("state").equals("待录分") && a != b, "请核对场次，比分不可相同或重复提交");
    int winner = n(f, a > b ? "home" : "away");
    db.update("update fixture set hs=?,vs=?,winner=?,state='已完赛' where id=?", a, b, winner, id);
    if (f.get("mode").equals("单败淘汰")) advance(cid, n(f, "stage"), n(f, "slot"), winner);
  }
}
