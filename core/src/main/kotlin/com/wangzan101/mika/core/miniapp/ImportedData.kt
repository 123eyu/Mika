package com.wangzan101.mika.core.miniapp

import java.io.File

/** 导入包里 data.db 能不能用。 */
sealed interface DataCheck {
    /** 能用；[rows] 是清单里每张表的行数。 */
    data class Usable(val rows: Map<String, Int>) : DataCheck {
        val total: Int get() = rows.values.sum()
    }

    /** 不能用；[reason] 是给人看的英文原因。 */
    data class Unusable(val reason: String) : DataCheck
}

/**
 * 导入包里带的 data.db（设计稿 §12.2 第 3 步）。这是别人给的文件，导出时虽然已经把来源改成 import、删了变化记录，
 * 导入这边一概不信：先 [check] 它是不是完好的 SQLite、清单里的每张表、每一列在不在、存储类型和值对不对；
 * 能用时 [copy] 只按清单把行拷进新建的库，来源一律写 import。来源库的表结构、触发器、视图、多出来的表和列、
 * 内部表都不带过来，新库的结构始终只由清单建出。
 */
object ImportedData {
    /** 每条检查查询的时限：5 MB 的库远用不了这么久，超了多半是做了手脚的库。 */
    private const val TIMEOUT_MS = 2_000L

    /** 每张用户表都有的内部列及其存储类型（见 [SchemaSql]）。 */
    private val INTERNAL = linkedMapOf("_id" to "INTEGER", "_created" to "INTEGER", "_updated" to "INTEGER", "_source" to "TEXT")

    /**
     * 查 [file] 能不能按清单 [m] 导入。[file] 要是一份可以随便动的临时副本：打开时会按读写方式打开（WAL 的库只读打不开）。
     * 打不开、坏了、缺表缺列、类型不对、值的种类不对都是 [DataCheck.Unusable]。
     */
    fun check(file: File, m: MiniAppManifest, opener: SqlOpener): DataCheck = try {
        opener.open(file, false).use { inspect(it, m) }
    } catch (e: Exception) {
        DataCheck.Unusable("not a readable SQLite database: ${e.message ?: e.javaClass.simpleName}")
    }

    /**
     * 把 [source]（先过 [check]，这里再查一遍）里清单 [m] 每张表的行拷进 [target]：[target] 是按同一份清单刚建好的库，
     * 表都是空的。保留 `_id`（ref 列靠它）和建立、修改时间，来源一律 import；只拷清单里声明的列。
     * 在一个事务里拷完，任何一行出错都整体回滚。返回拷进去的行数；不能用时抛 [IllegalArgumentException]。
     */
    fun copy(source: File, target: SqlDb, m: MiniAppManifest, opener: SqlOpener): Int {
        val (check, rows) = try {
            opener.open(source, false).use { src ->
                when (val c = inspect(src, m)) {
                    is DataCheck.Unusable -> c to emptyMap()
                    is DataCheck.Usable -> c to m.tables.mapValues { (t, decl) -> src.query(select(t, decl), timeoutMs = TIMEOUT_MS) }
                }
            }
        } catch (e: Exception) {
            DataCheck.Unusable("not a readable SQLite database: ${e.message ?: e.javaClass.simpleName}") to emptyMap()
        }
        if (check is DataCheck.Unusable) throw IllegalArgumentException(check.reason)
        return target.tx {
            rows.entries.sumOf { (t, r) ->
                val left = target.query("SELECT count(*) FROM ${SchemaSql.quote(t)}").rows.single().single() as Long
                require(left == 0L) { "table $t of the new mini app is not empty" }
                val cols = r.columns + "_source"
                val insert = "INSERT INTO ${SchemaSql.quote(t)} (${cols.joinToString(", ") { SchemaSql.quote(it) }}) " +
                    "VALUES (${r.columns.joinToString(", ") { "?" }}, 'import')"
                r.rows.forEach { target.exec(insert, it) }
                r.rows.size
            }
        }
    }

    /** 清单里这张表要拷的列：内部列里除了来源，再加声明的列。 */
    private fun select(table: String, decl: TableDecl): String {
        val cols = INTERNAL.keys.filter { it != "_source" } + decl.columns.keys
        return "SELECT ${cols.joinToString(", ") { SchemaSql.quote(it) }} FROM ${SchemaSql.quote(table)} ORDER BY _id"
    }

    private fun inspect(db: SqlDb, m: MiniAppManifest): DataCheck {
        val ok = db.query("PRAGMA quick_check", timeoutMs = TIMEOUT_MS).rows.firstOrNull()?.firstOrNull()
        if (ok != "ok") return DataCheck.Unusable("the database is damaged")
        val master = db.query("SELECT name, type, sql FROM sqlite_master", timeoutMs = TIMEOUT_MS).rows
            .associate { (it[0] as? String) to (it[1] as? String to it[2] as? String) }
        val rows = LinkedHashMap<String, Int>()
        for ((table, decl) in m.tables) {
            val (type, sql) = master[table] ?: return DataCheck.Unusable("table $table is missing")
            // 视图、虚表读起来会跑别人写的东西（递归查询、扩展模块），只认普通表
            if (type != "table" || sql.orEmpty().trimStart().startsWith("CREATE VIRTUAL", ignoreCase = true)) {
                return DataCheck.Unusable("$table is not a plain table")
            }
            val q = SchemaSql.quote(table)
            val physical = db.query("PRAGMA table_info($q)", timeoutMs = TIMEOUT_MS).let { r ->
                val name = r.columns.indexOf("name")
                val ty = r.columns.indexOf("type")
                r.rows.associate { it[name] as String to (it[ty] as? String).orEmpty() }
            }
            val wanted = INTERNAL + decl.columns.mapValues { SchemaSql.sqlType(it.value.type) }
            wanted.forEach { (col, ty) ->
                if (!physical[col].equals(ty, ignoreCase = true)) return DataCheck.Unusable("$table.$col is missing or is not $ty")
            }
            // 值的种类要和列对得上：整数列只有整数，小数列整数或小数，文字列只有文字；_id 不能空。不收二进制
            val wrong = wanted.entries.joinToString(" OR ") { (col, ty) -> "typeof(${SchemaSql.quote(col)}) NOT IN (${allowed(col, ty)})" }
            val bad = db.query("SELECT count(*) FROM $q WHERE $wrong", timeoutMs = TIMEOUT_MS).rows.single().single() as Long
            if (bad > 0) return DataCheck.Unusable("$table has $bad rows with values of the wrong type")
            val counts = db.query("SELECT count(*), count(DISTINCT _id) FROM $q", timeoutMs = TIMEOUT_MS).rows.single()
            if (counts[0] != counts[1]) return DataCheck.Unusable("$table has repeated _id values")
            rows[table] = (counts[0] as Long).toInt()
        }
        return DataCheck.Usable(rows)
    }

    private fun allowed(col: String, sqlType: String): String = when {
        col == "_id" -> "'integer'"
        sqlType == "INTEGER" -> "'integer', 'null'"
        sqlType == "REAL" -> "'real', 'integer', 'null'"
        else -> "'text', 'null'"
    }
}
