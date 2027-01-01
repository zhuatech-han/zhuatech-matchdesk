package cn.zhuatech.matchdesk;

import static cn.zhuatech.matchdesk.Rules.*;

import jakarta.servlet.http.*;
import java.time.*;
import java.util.*;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class Api {
  final Book book;
  final JdbcTemplate db;
  final BCryptPasswordEncoder encoder;
  final String dummy;

  Api(Book book, JdbcTemplate db, BCryptPasswordEncoder encoder) {
    this.book = book;
    this.db = db;
    this.encoder = encoder;
    dummy = encoder.encode(UUID.randomUUID().toString());
  }

  User current(HttpServletRequest r) {
    var session = r.getSession(false);
    User u = book.active(session == null ? null : (User) session.getAttribute("user"), false);
    String expected = r.getHeader("X-Account");
    if (expected != null && !expected.equals(u.login())) throw new Problem(401, "登录账号已切换");
    return u;
  }

  void header(String h) {
    if (!"1".equals(h)) throw new Problem(403, "无效请求");
  }

  @PostMapping("/login")
  Object login(
      HttpServletRequest r,
      @RequestHeader(value = "X-MatchDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> data) {
    header(h);
    String login = field(data, "login", 32), pass = field(data, "password", 72);
    if (data.get("password").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
      throw new Problem("密码长度超限");
    var users =
        db.queryForList(
            "select id,login,label,passhash,kind,revision from account where login=? and enabled=1",
            login);
    boolean valid =
        encoder.matches(
            data.get("password"),
            users.isEmpty() ? dummy : users.getFirst().get("passhash").toString());
    if (!valid || users.isEmpty() || pass.isEmpty()) {
      book.audit("访客", "登录", "账号或密码错误", "失败");
      throw new Problem(401, "账号或密码错误");
    }
    var a = users.getFirst();
    var u =
        new User(
            (int) a.get("id"),
            (String) a.get("login"),
            (String) a.get("label"),
            (String) a.get("kind"),
            (int) a.get("revision"));
    if (r.getSession(false) != null) r.getSession().invalidate();
    r.getSession(true).setAttribute("user", u);
    book.audit(u.login(), "登录", u.kind(), "成功");
    return u;
  }

  @PostMapping("/logout")
  Object logout(
      HttpServletRequest r, @RequestHeader(value = "X-MatchDesk", defaultValue = "") String h) {
    header(h);
    if (r.getSession(false) != null) r.getSession().invalidate();
    return Map.of("ok", true);
  }

  @ExceptionHandler(Problem.class)
  ResponseEntity<?> problem(Problem p) {
    return ResponseEntity.status(p.status).body(Map.of("message", p.getMessage()));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409).body(Map.of("message", "账号或参赛记录已存在，请核对记录"));
  }

  @ExceptionHandler(DataAccessException.class)
  ResponseEntity<?> unavailable() {
    return ResponseEntity.status(503).body(Map.of("message", "数据库繁忙，请刷新核对后重试"));
  }

  @GetMapping("/session")
  Object session(HttpServletRequest r) {
    return current(r);
  }

  @PostMapping("/command")
  Object command(
      HttpServletRequest r,
      @RequestHeader(value = "X-MatchDesk", defaultValue = "") String h,
      @RequestBody Map<String, String> d) {
    header(h);
    String op = field(d, "op", 16);
    User u = Set.of("报名", "自查", "申请退款", "撤销报名").contains(op) ? null : current(r);
    try {
      return book.command(u, op, d);
    } catch (Problem | DataAccessException e) {
      book.audit(
          u == null ? "选手" : u.login(),
          op.matches("[一-龥]{2,10}") ? op : "请求",
          "操作未完成",
          e instanceof Problem p && p.status == 403 ? "拒绝" : "失败");
      throw e;
    }
  }

  @ExceptionHandler({
    IllegalArgumentException.class,
    java.time.DateTimeException.class,
    org.springframework.http.converter.HttpMessageNotReadableException.class
  })
  ResponseEntity<?> invalid() {
    return ResponseEntity.badRequest().body(Map.of("message", "请核对日期、数字及表单格式"));
  }

  @GetMapping("/events")
  Object events(
      @RequestParam(defaultValue = "") String channel, @RequestParam(defaultValue = "0") int id) {
    var events =
        db.queryForList(
            "select * from contest where state<>'草稿' and (?=0 or id=?) order by starts desc",
            id,
            id);
    for (var e : events) {
      Object cid = e.get("id");
      e.put("remaining", Book.n(e, "cap") - book.used(cid, 0));
      e.put(
          "tickets",
          db.queryForList(
              "select id,title,fee,state,rev,cap,cap-(select count(*) from entrant where tid=t.id and "
                  + Book.LIVE
                  + ") remaining from ticket t where cid=? order by id",
              cid));
      e.put(
          "notices",
          db.queryForList(
              "select title,body,created from notice where cid=? and state='已发布' order by id desc",
              cid));
      if (!channel.isBlank())
        e.put(
            "source",
            Book.one(
                    db.queryForList(
                        "select title from channel where cid=? and code=? and state='启用'",
                        cid,
                        channel))
                .get("title"));
    }
    return Map.of("events", events, "now", now().format(Book.TIME));
  }

  @GetMapping("/page")
  @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
  public Object page(
      HttpServletRequest r,
      @RequestParam String kind,
      @RequestParam(defaultValue = "0") int cid,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "") String q,
      @RequestParam(defaultValue = "") String state,
      @RequestParam(defaultValue = "false") boolean export) {
    User u = current(r);
    if (page < 1 || page > 100000 || q.length() > 80) throw new Problem("查询条件无效");
    boolean global = Set.of("员工", "审计").contains(kind);
    if (global || export || !Set.of("赛事", "选手", "赛程", "积分", "成绩", "公告").contains(kind))
      u.require(u.admin());
    if (!global && !kind.equals("赛事")) book.scope(u, cid);
    var args = new ArrayList<Object>();
    String sql =
        switch (kind) {
          case "赛事" ->
              "select c.*,(select count(*) from entrant where cid=c.id and "
                  + Book.LIVE
                  + ") used,(select count(*) from entrant where cid=c.id and state='已签到') arrived from contest c where "
                  + (u.admin() ? "1=1" : "id=" + book.scopeId(u));
          case "票档" ->
              "select t.*,(select count(*) from entrant where tid=t.id and "
                  + Book.LIVE
                  + ") used from ticket t where cid=?";
          case "渠道" ->
              "select c.*,(select count(*) from entrant where sourceid=c.id and "
                  + Book.LIVE
                  + ") used,(select coalesce(sum(fee),0) from entrant where sourceid=c.id and state in ('已缴费','已签到','退款中')) amount from channel c where cid=?";
          case "公告" -> "select * from notice where cid=?";
          case "选手", "成绩" ->
              "select e.id,e.title,e.phone,e.answers,e.fee,e.state,e.pool,e.score,e.rev,e.created,e.checked,t.title ticket,coalesce(c.title,'直接报名') source from entrant e join ticket t on e.tid=t.id left join channel c on c.id=e.sourceid where e.cid=?"
                  + (kind.equals("成绩") ? " and e.state='已签到'" : "");
          case "赛程" -> Book.GAMES + " where cid=?";
          case "积分" -> Book.STANDINGS;
          case "收支" ->
              "select l.*,e.title player,t.title ticket from ledger l join entrant e on l.eid=e.id join ticket t on t.id=e.tid where l.cid=?";
          case "日报" ->
              "select min(e.id) id,concat(date(min(e.created)),' · ',t.title) title,count(distinct e.batch) orders,count(*) people,sum(e.state='已签到') arrived,sum(if(e.state in ('已缴费','退款中','已签到','已退款'),e.fee,0)) gross,sum(if(e.state='已退款',e.fee,0)) returned,sum(if(e.state in ('已缴费','退款中','已签到'),e.fee,0)) amount from entrant e join ticket t on t.id=e.tid where e.cid=? group by date(e.created),t.title";
          case "员工" ->
              "select a.id,a.login title,a.label,c.title competition,a.kind,if(enabled,'启用','停用') state,a.revision rev from account a left join contest c on a.scope=c.id where kind<>'admin'";
          case "审计" -> "select id,event title,target,actor,result state,created from audit";
          case "更正记录" ->
              "select l.*,e.title from change_log l join entrant e on e.id=l.eid where l.cid=?";
          default -> throw new Problem("未知列表");
        };
    if (!global && !kind.equals("赛事")) args.add(cid);
    String where = " from (" + sql + ") v where 1=1";
    if (!q.isBlank()) {
      where +=
          " and instr(concat_ws(' ',id,title"
              + (kind.equals("选手") || kind.equals("成绩")
                  ? ",phone,ticket,pool,source"
                  : kind.equals("审计")
                      ? ",actor,target"
                      : kind.equals("赛程") ? ",duel" : kind.equals("收支") ? ",player,memo" : "")
              + "),?)>0";
      args.add(q);
    }
    if (!state.isEmpty() && Set.of("赛事", "选手", "票档", "渠道", "赛程", "公告", "员工", "审计").contains(kind)) {
      where += " and state=?";
      args.add(state);
    }
    int total = db.queryForObject("select count(*)" + where, Integer.class, args.toArray());
    String sort =
        switch (kind) {
          case "赛程" -> "pool,stage,slot";
          case "积分" -> "pool,points desc,diff desc,id";
          default -> "id desc";
        };
    args.add(export ? Math.max(1, total) : 8);
    args.add(export ? 0 : (page - 1) * 8);
    return Map.of(
        "total",
        total,
        "rows",
        db.queryForList(
            "select *" + where + " order by " + sort + " limit ? offset ?", args.toArray()));
  }
}
