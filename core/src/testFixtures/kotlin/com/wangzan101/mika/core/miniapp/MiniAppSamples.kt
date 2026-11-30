package com.wangzan101.mika.core.miniapp

/** 测试用的三个样板小应用（设计稿 §17）：账本照抄 §6.2 的清单，另两份照同样写法；界面都是最小能用的一页。 */
object MiniAppSamples {
    const val LEDGER_JSON = """
{
  "schema": 1,
  "name": "账本",
  "description": "记录日常花销，按分类和月份看汇总",
  "forMika": "用户说花了多少钱、买了什么时用「记一笔」；问花销、预算时用「汇总」。金额单位是元。",
  "tables": {
    "entries": {
      "columns": {
        "amount":   { "type": "money", "required": true },
        "category": { "type": "enum", "values": ["吃饭", "交通", "购物", "其他"], "default": "其他" },
        "note":     { "type": "text" },
        "at":       { "type": "time", "default": "now" }
      }
    }
  },
  "actions": {
    "add":     { "title": "记一笔", "kind": "insert", "table": "entries" },
    "remove":  { "title": "删除", "kind": "delete", "table": "entries" },
    "summary": { "title": "汇总", "kind": "aggregate", "table": "entries",
                 "groupBy": ["category"], "sum": ["amount"],
                 "filters": { "from": "at >=", "to": "at <" } }
  },
  "feeds": [
    { "id": "bank", "title": "银行扣款通知自动记账",
      "on": { "notification": { "apps": [], "match": "(支出|消费|扣款)\\D*(?<amount>\\d+(\\.\\d+)?)元" } },
      "then": "add", "fill": { "category": "其他" } }
  ],
  "uses": ["ai"],
  "ui": "ui/index.html"
}
"""

    const val LEDGER_HTML = """<!doctype html>
<html lang="zh">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>账本</title>
  <link rel="stylesheet" href="https://lib.mika.local/1/mika-ui.css">
  <script type="module" src="https://lib.mika.local/1/mika-ui.js"></script>
</head>
<body>
  <mika-form action="add"></mika-form>
  <mika-list action="summary"></mika-list>
</body>
</html>
"""

    /** 价格盯梢（设计稿 §17 第 2 个）：记要盯的商品，定时派 Mika 去看现价写进库，界面画价格折线。 */
    const val PRICE_WATCH_JSON = """
{
  "schema": 1,
  "name": "价格盯梢",
  "description": "盯几件商品的价格，定时去看现价，画出价格走势",
  "forMika": "用户想盯某件商品降价时用「加商品」；问价格走势时查 prices；去看现价后用「记价格」。金额单位是元。",
  "tables": {
    "products": {
      "columns": {
        "name":   { "type": "text", "required": true },
        "url":    { "type": "text" },
        "target": { "type": "money" }
      }
    },
    "prices": {
      "columns": {
        "product": { "type": "ref", "ref": "products", "required": true },
        "price":   { "type": "money", "required": true },
        "at":      { "type": "time", "default": "now" }
      }
    }
  },
  "actions": {
    "add_product":    { "title": "加商品", "kind": "insert", "table": "products" },
    "remove_product": { "title": "不盯了", "kind": "delete", "table": "products" },
    "record_price":   { "title": "记价格", "kind": "insert", "table": "prices" },
    "history":        { "title": "价格走势", "kind": "query", "table": "prices",
                        "filters": { "product": "product =", "from": "at >=" }, "orderBy": "at asc", "limit": 1000 },
    "lowest":         { "title": "最低价", "kind": "aggregate", "table": "prices",
                        "groupBy": ["product"], "min": ["price"], "max": ["at"] },
    "check_now":      { "title": "现在去看", "kind": "ask_mika", "params": ["product", "name", "url"],
                        "goal": "打开 {{url}} 看「{{name}}」现在的价格，用 miniapp_run 记下（product 填 {{product}}）" }
  },
  "feeds": [
    { "id": "daily", "title": "每天看两次现价",
      "on": { "schedule": { "dailyAt": ["09:00", "21:00"] } },
      "goal": "逐个打开 products 表里每件商品的 url，看现在的价格",
      "then": "record_price" }
  ],
  "uses": ["task"],
  "ui": "ui/index.html"
}
"""

    const val PRICE_WATCH_HTML = """<!doctype html>
<html lang="zh">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>价格盯梢</title>
  <link rel="stylesheet" href="https://lib.mika.local/1/mika-ui.css">
  <script type="module" src="https://lib.mika.local/1/mika-ui.js"></script>
</head>
<body>
  <mika-form action="add_product"></mika-form>
  <mika-list query="SELECT _id, name, target FROM products ORDER BY _id"></mika-list>
  <mika-chart type="line" action="history" x="at" y="price"></mika-chart>
  <mika-ask action="check_now"></mika-ask>
</body>
</html>
"""

    /** 取件码面板（设计稿 §17 第 3 个）：从快递通知里取出取件码，取完划掉。 */
    const val PARCEL_JSON = """
{
  "schema": 1,
  "name": "取件码面板",
  "description": "快递通知里的取件码自动记下来，取完划掉",
  "forMika": "用户问有没有快递没取、取件码是多少时用「待取」；用户说取了时用「取了」。",
  "tables": {
    "parcels": {
      "columns": {
        "code":   { "type": "text", "required": true },
        "place":  { "type": "text" },
        "picked": { "type": "bool", "default": false },
        "at":     { "type": "time", "default": "now" }
      }
    }
  },
  "actions": {
    "add":     { "title": "记取件码", "kind": "insert", "table": "parcels" },
    "pick":    { "title": "取了", "kind": "update", "table": "parcels", "params": ["picked"] },
    "remove":  { "title": "删除", "kind": "delete", "table": "parcels" },
    "pending": { "title": "待取", "kind": "query", "table": "parcels",
                 "filters": { "picked": "picked =" }, "orderBy": "at desc", "limit": 100 }
  },
  "feeds": [
    { "id": "notice", "title": "快递通知自动记取件码",
      "on": { "notification": { "apps": [], "match": "取件码[:：\\s]*(?<code>[0-9A-Za-z]+(-[0-9A-Za-z]+)*)" } },
      "then": "add", "ai": true }
  ],
  "uses": ["ai"],
  "ui": "ui/index.html"
}
"""

    const val PARCEL_HTML = """<!doctype html>
<html lang="zh">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>取件码面板</title>
  <link rel="stylesheet" href="https://lib.mika.local/1/mika-ui.css">
  <script type="module" src="https://lib.mika.local/1/mika-ui.js"></script>
</head>
<body>
  <mika-checklist action="pending" column="picked" update="pick"></mika-checklist>
  <mika-empty>没有待取的快递</mika-empty>
</body>
</html>
"""
}
