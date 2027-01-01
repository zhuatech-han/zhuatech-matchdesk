[中文](README.md) | [English](README.en.md)

# MatchDesk · Tournament registration and results

[ZhiHua Technology (Shanghai Rujing Zhihua Information Technology Co., Ltd.)](https://www.zhuatech.cn/) · v1.0.0 · Vue 3, Spring Boot and MySQL 8.4

Manage event capacity, ticket tiers, check-in and competition draws. Recorded scores advance winners or update group standings. Each entrant gets a private lookup code for their pass, fixtures and published results. The interface is in Chinese.

Licensing and customization · [han@zhuatech.cn](mailto:han@zhuatech.cn) · [jack@zhuatech.cn](mailto:jack@zhuatech.cn) · WhatsApp [+86 17521234993](https://wa.me/8617521234993)

[Installation](#installation) · [Operator guide in Chinese](docs/operations.md) · [Non-commercial license](LICENSE)

![Knockout bracket bracket](docs/images/bracket.png)


## Registration and private lookup

These screenshots use synthetic data. Each entrant supplies contact details and up to five additional fields. Payments and refunds are recorded manually. No payment, WeChat, SMS or gate integration is included.
 <img src="docs/images/public-390.png" width="208" alt="Registration and private lookup public-390">  <img src="docs/images/race.png" width="208" alt="Registration and private lookup race">  <img src="docs/images/form.png" width="208" alt="Registration and private lookup form">  <img src="docs/images/result.png" width="208" alt="Registration and private lookup result">

## Event directory

![Event directory list-1440](docs/images/list-1440.png)


## Mobile administration
 <img src="docs/images/list-390.png" width="208" alt="Mobile administration list-390">  <img src="docs/images/drawer-390.png" width="208" alt="Mobile administration drawer-390">  <img src="docs/images/edit-390.png" width="208" alt="Mobile administration edit-390">  <img src="docs/images/roster-mobile.png" width="208" alt="Mobile administration roster-mobile">

## Tiers, referral channels and entrants

![Tiers, referral channels and entrants tickets](docs/images/tickets.png)

![Tiers, referral channels and entrants channels](docs/images/channels.png)

![Tiers, referral channels and entrants roster](docs/images/roster.png)


## Scoring and round-robin standings

![Scoring and round-robin standings score](docs/images/score.png)

![Scoring and round-robin standings ranking](docs/images/ranking.png)


## Import and correction history

![Import and correction history import](docs/images/import.png)

![Import and correction history results](docs/images/results.png)

![Import and correction history changes](docs/images/changes.png)


## Receipts, refunds and daily totals

![Receipts, refunds and daily totals ledger](docs/images/ledger.png)

![Receipts, refunds and daily totals daily](docs/images/daily.png)


## Notices, officials and audit history

![Notices, officials and audit history notices](docs/images/notices.png)

![Notices, officials and audit history staff](docs/images/staff.png)

![Notices, officials and audit history audit](docs/images/audit.png)


## Additional test views
 [list-1366](docs/images/list-1366.png)  [list-360](docs/images/list-360.png)  [public-1366](docs/images/public-1366.png)  [public-1440](docs/images/public-1440.png)  [public-360](docs/images/public-360.png)  [login](docs/images/login.png)  [drawer-1440](docs/images/drawer-1440.png)  [edit-1440](docs/images/edit-1440.png)  [bracket-mobile](docs/images/bracket-mobile.png)  [ranking-mobile](docs/images/ranking-mobile.png)

## Installation

Use Docker Compose v2 and Node.js 24.19 or later in the 24.x series. From the extracted project directory, run the following commands.

```sh
node scripts/init-env.js
docker compose up -d --build --wait --wait-timeout 240
docker compose ps
```

Open [registration](http://127.0.0.1:4357/) or the [admin console](http://127.0.0.1:4357/admin.html). Sign in as admin with the random ADMIN_PASSWORD in the local .env file. Keep it private. Create an event and a ticket tier before accepting entries. Deploy one instance per organizer. For external access use HTTPS and COOKIE_SECURE=true.

Unpaid entries hold capacity until cancelled. Operators promote the first waiting entrant per tier. Check-in blocks refunds. Draws lock the roster. Knockout games cover the full field and round robins run per group. Fixture scores are final. Separate XLSX results support audited corrections. Keep each lookup code private.

Run node scripts/database.js backup for a checked SQL dump. Only restore to an empty database. See the [operator guide](docs/operations.md) for recovery and disposable test commands.

## Licensing and support

Personal study, research and non-commercial exchange are allowed under the included license. Commercial use, enterprise deployment and custom development require written authorization. Submit sanitized reproduction steps and send security reports privately to [han@zhuatech.cn](mailto:han@zhuatech.cn). [Third-party terms](vendor/README.md).

UI workflow · [unslop](https://github.com/heydamir/unslop) by Damir Sokolovsky (@heydamir), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

| WeChat zhuatech | WeChat zhuatech2 |
| --- | --- |
| <img src="public/brand/wechat-zhuatech.png" width="180" alt="WeChat zhuatech"> | <img src="public/brand/wechat-zhuatech2.png" width="180" alt="WeChat zhuatech2"> |
