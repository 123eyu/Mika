package com.wangzan101.mika.core.miniapp

/** 测试用的示例小应用：账本照抄设计稿 §6.2 的清单，界面是最小能用的一页。 */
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
}
