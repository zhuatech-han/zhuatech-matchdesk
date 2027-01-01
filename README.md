[中文](README.md) | [English](README.en.md)

# MatchDesk · 知华比赛报名与成绩查询系统

[知华科技（上海如静知华信息科技有限公司）](https://www.zhuatech.cn/) · v1.0.0 · Vue 3、Spring Boot、MySQL 8.4

主办方按赛事和票档分别控制名额，现场按参赛号核验、分组和抽签。裁判提交比分后，单败胜者进入下一轮，循环赛积分同步更新。选手凭个人查询码查看参赛证、对阵与成绩。

**商业授权与定制**　微信 zhuatech、zhuatech2 · [微信二维码](#授权与联系) · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn)

[安装启动](#安装启动) · [操作手册](docs/operations.md) · [非商业许可](LICENSE)

![单败晋级 bracket](docs/images/bracket.png)


## 选手报名与自查

以下均为模拟赛事。每人填写独立联系人及最多五个自定义字段。线上仅登记线下缴退款，未接入微信、短信、支付或闸机。
 <img src="docs/images/public-390.png" width="208" alt="选手报名与自查 public-390">  <img src="docs/images/race.png" width="208" alt="选手报名与自查 race">  <img src="docs/images/form.png" width="208" alt="选手报名与自查 form">  <img src="docs/images/result.png" width="208" alt="选手报名与自查 result">

## 赛事列表

![赛事列表 list-1440](docs/images/list-1440.png)


## 手机端管理
 <img src="docs/images/list-390.png" width="208" alt="手机端管理 list-390">  <img src="docs/images/drawer-390.png" width="208" alt="手机端管理 drawer-390">  <img src="docs/images/edit-390.png" width="208" alt="手机端管理 edit-390">  <img src="docs/images/roster-mobile.png" width="208" alt="手机端管理 roster-mobile">

## 票档、渠道与名单

![票档、渠道与名单 tickets](docs/images/tickets.png)

![票档、渠道与名单 channels](docs/images/channels.png)

![票档、渠道与名单 roster](docs/images/roster.png)


## 裁判录分与循环赛

![裁判录分与循环赛 score](docs/images/score.png)

![裁判录分与循环赛 ranking](docs/images/ranking.png)


## 批量发布与更正

![批量发布与更正 import](docs/images/import.png)

![批量发布与更正 results](docs/images/results.png)

![批量发布与更正 changes](docs/images/changes.png)


## 缴退费与日报

![缴退费与日报 ledger](docs/images/ledger.png)

![缴退费与日报 daily](docs/images/daily.png)


## 公告、工作人员与日志

![公告、工作人员与日志 notices](docs/images/notices.png)

![公告、工作人员与日志 staff](docs/images/staff.png)

![公告、工作人员与日志 audit](docs/images/audit.png)


## 更多实测截图
 [list-1366](docs/images/list-1366.png)  [list-360](docs/images/list-360.png)  [public-1366](docs/images/public-1366.png)  [public-1440](docs/images/public-1440.png)  [public-360](docs/images/public-360.png)  [login](docs/images/login.png)  [drawer-1440](docs/images/drawer-1440.png)  [edit-1440](docs/images/edit-1440.png)  [bracket-mobile](docs/images/bracket-mobile.png)  [ranking-mobile](docs/images/ranking-mobile.png)

## 安装启动

需要 Docker Compose v2 和 Node.js 24.19+。在解压后的项目根目录运行以下命令。

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
```

[报名与查询](http://127.0.0.1:4357/) · [后台](http://127.0.0.1:4357/admin.html)。管理员为 admin，随机初始密码见本机 .env 中的 ADMIN_PASSWORD。请妥善保管。首次使用先新建赛事和票档。独立主办方部署，对外使用 HTTPS 并设置 COOKIE_SECURE=true。

按人占位，未缴费不自动释放。候补按票档由主管顺序转正。已签到不可退款。抽签锁定名单，单败全场混抽，循环赛按组。录分不能撤回。Excel 成绩另行发布，凭证查询码由选手自行保管。部署、备份恢复和空库测试详见[操作手册](docs/operations.md)。

## 授权与联系

上海如静知华信息科技有限公司提供源码供个人学习、研究和非商业交流。商业交付、企业部署及二次开发须取得书面授权。问题反馈请附脱敏复现步骤，安全问题请私信 [han@zhuatech.cn](mailto:han@zhuatech.cn)。[第三方声明](vendor/README.md)。

UI workflow · [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

| 微信 zhuatech | 微信 zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="微信 zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="微信 zhuatech2"> |
