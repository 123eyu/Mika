package com.wangzan101.mika.core.miniapp

import java.io.File

/** 导入的 data.db 为什么不能用：界面按它给出当地语言的说法，英文细节只进日志。 */
enum class DataProblem {
    /** 不是能打开的 SQLite 库。 */
    Unreadable,

    /** 库坏了（quick_check 不过）。 */
    Damaged,

    /** 清单里的表库里没有。 */
    MissingTable,

    /** 同名的是视图或虚表。 */
    NotPlainTable,

    /** 缺列或列的类型不对。 */
    ColumnMismatch,

    /** 有值和列对不上（存储类型、枚举选项、bool、日期、JSON、文件路径、_id 范围）。 */
    WrongValue,

    /** _id 有重复。 */
    RepeatedId,

    /** 查过能用，拷的时候出错了（只在装的时候出现）。 */
    CopyFailed,
}

/** 导入包里 data.db 能不能用。 */
sealed interface DataCheck {
    /** 能用；[rows] 是清单里每张表的行数。 */
    data class Usable(val rows: Map<String, Int>) : DataCheck {
        val total: Int get() = rows.values.sum()
    }

    /** 不能用；[problem] 给界面，[detail] 是只进日志的英文细节。 */
    data class Unusable(val problem: DataProblem, val detail: String) : DataCheck
}

/** [ImportedData.copy] 拒绝时抛的，带上原因。 */
class ImportedDataException(val problem: DataProblem, detail: String) : IllegalArgumentException(detail)

/**
 * 导入包里带的 data.db（设计稿 §12.2 第 3 步）。这是别人给的文件，导出时虽然已经把来源改成 import、删了变化记录，
 * 导入这边一概不信：先 [check] 它是不是完好的 SQLite、清单里的每张表、每一列在不在、存储类型和值对不对——
 * 每个值都按写入时的同一套转换（[Values.fromStored]）再过一遍，`_id` 要在 1..[MAX_ID]；
 * 能用时 [copy] 只按清单把转换过的行拷进新建的库，来源一律写 import。来源库的表结构、触发器、视图、
 * 多出来的表和列、内部表都不带过来，新库的结构始终只由清单建出。
 */
object ImportedData {
    /** 每条检查查询的时限：5 MB 的库远用不了这么久，超了多半是做了手脚的库。 */
    private const val TIMEOUT_MS = 2_000L

    /**
     * `_id` 的上限：页面拿到的是 JS 数字，超过 2^53 - 1 就不准了；而且离 Long 上限还远，
     * 拷进来之后 AUTOINCREMENT 还能接着往下排（顶到上限会 SQLITE_FULL，之后一行都记不了）。
     */
    const val MAX_ID = (1L shl 53) - 1

    /** 每张用户表都有的内部列及其存储类型（见 [SchemaSql]）。 */
    private val INTERNAL = linkedMapOf("_id" to "INTEGER", "_created" to "INTEGER", "_updated" to "INTEGER", "_source" to "TEXT")

    /** 查过的结果，能用时带上转换过的行（按 [select] 的列）。 */
    private class Read(val check: DataCheck, val rows: Map<String, SqlRows> = emptyMap())

    /**
     * 查 [file] 能不能按清单 [m] 导入。[file] 要是一份可以随便动的临时副本：打开时会按读写方式打开（WAL 的库只读打不开）。
     * 打不开、坏了、缺表缺列、类型不对、值对不上都是 [DataCheck.Unusable]。
     */
    fun check(file: File, m: MiniAppManifest, opener: SqlOpener): DataCheck = read(file, m, opener).check

    /**
     * 把 [source]（先过 [check]，这里再查一遍）里清单 [m] 每张表的行拷进 [target]：[target] 是按同一份清单刚建好的库，
     * 表都是空的。保留 `_id`（ref 列靠它）和建立、修改时间，来源一律 import；只拷清单里声明的列，值是转换过的。
     * 在一个事务里拷完，任何一行出错都整体回滚。返回拷进去的行数；不能用时抛 [ImportedDataException]。
     */
    fun copy(source: File, target: SqlDb, m: MiniAppManifest, opener: SqlOpener): Int {
        val read = read(source, m, opener)
        (read.check as? DataCheck.Unusable)?.let { throw ImportedDataException(it.problem, it.detail) }
        return target.tx {
            read.rows.entries.sumOf { (t, r) ->
                val left = target.query("SELECT count(*) FROM ${SchemaSql.quote(t)}").rows.single().single() as Long
                if (left != 0L) throw ImportedDataException(DataProblem.CopyFailed, "table $t of the new mini app is not empty")
                val cols = r.columns + "_source"
                val insert = "INSERT INTO ${SchemaSql.quote(t)} (${cols.joinToString(", ") { SchemaSql.quote(it) }}) " +
                    "VALUES (${r.columns.joinToString(", ") { "?" }}, 'import')"
                r.rows.forEach { target.exec(insert, it) }
                r.rows.size
            }
        }
    }

    private fun read(file: File, m: MiniAppManifest, opener: SqlOpener): Read = try {
        opener.open(file, false).use { inspect(it, m) }
    } catch (e: ImportedDataException) {
        Read(DataCheck.Unusable(e.problem, e.message.orEmpty()))
    } catch (e: Exception) {
        Read(DataCheck.Unusable(DataProblem.Unreadable, "not a readable SQLite database: ${e.message ?: e.javaClass.simpleName}"))
    }

    /** 清单里这张表要拷的列：内部列里除了来源，再加声明的列。 */
    private fun select(table: String, decl: TableDecl): String {
        val cols = INTERNAL.keys.filter { it != "_source" } + decl.columns.keys
        return "SELECT ${cols.joinToString(", ") { SchemaSql.quote(it) }} FROM ${SchemaSql.quote(table)} ORDER BY _id"
    }

    private fun inspect(db: SqlDb, m: MiniAppManifest): Read {
        fun bad(p: DataProblem, detail: String) = Read(DataCheck.Unusable(p, detail))
        val ok = db.query("PRAGMA quick_check", timeoutMs = TIMEOUT_MS).rows.firstOrNull()?.firstOrNull()
        if (ok != "ok") return bad(DataProblem.Damaged, "the database is damaged")
        val master = db.query("SELECT name, type, sql FROM sqlite_master", timeoutMs = TIMEOUT_MS).rows
            .associate { (it[0] as? String) to (it[1] as? String to it[2] as? String) }
        val counts = LinkedHashMap<String, Int>()
        val rows = LinkedHashMap<String, SqlRows>()
        for ((table, decl) in m.tables) {
            val (type, sql) = master[table] ?: return bad(DataProblem.MissingTable, "table $table is missing")
            // 视图、虚表读起来会跑别人写的东西（递归查询、扩展模块），只认普通表
            if (type != "table" || sql.orEmpty().trimStart().startsWith("CREATE VIRTUAL", ignoreCase = true)) {
                return bad(DataProblem.NotPlainTable, "$table is not a plain table")
            }
            val q = SchemaSql.quote(table)
            val physical = db.query("PRAGMA table_info($q)", timeoutMs = TIMEOUT_MS).let { r ->
                val name = r.columns.indexOf("name")
                val ty = r.columns.indexOf("type")
                r.rows.associate { it[name] as String to (it[ty] as? String).orEmpty() }
            }
            val wanted = INTERNAL + decl.columns.mapValues { SchemaSql.sqlType(it.value.type) }
            wanted.forEach { (col, ty) ->
                if (!physical[col].equals(ty, ignoreCase = true)) return bad(DataProblem.ColumnMismatch, "$table.$col is missing or is not $ty")
            }
            // 值的种类要和列对得上：整数列只有整数，小数列整数或小数，文字列只有文字；_id 不能空。不收二进制
            val wrong = wanted.entries.joinToString(" OR ") { (col, ty) -> "typeof(${SchemaSql.quote(col)}) NOT IN (${allowed(col, ty)})" }
            val badRows = db.query("SELECT count(*) FROM $q WHERE $wrong", timeoutMs = TIMEOUT_MS).rows.single().single() as Long
            if (badRows > 0) return bad(DataProblem.WrongValue, "$table has $badRows rows with values of the wrong type")
            val n = db.query("SELECT count(*), count(DISTINCT _id) FROM $q", timeoutMs = TIMEOUT_MS).rows.single()
            if (n[0] != n[1]) return bad(DataProblem.RepeatedId, "$table has repeated _id values")
            val r = db.query(select(table, decl), timeoutMs = TIMEOUT_MS)
            rows[table] = r.copy(rows = r.rows.map { clean(table, decl, r.columns, it) })
            counts[table] = r.rows.size
        }
        return Read(DataCheck.Usable(counts), rows)
    }

    /**
     * 一行里的每个值按写入时的同一套转换（[Values.fromStored]）再过一遍，返回要写进新库的值：
     * 枚举不在选项里、bool 不是 0/1、日期或 JSON 写坏了、文件路径越界都不收；`_id` 要在 1..[MAX_ID]。
     */
    private fun clean(table: String, decl: TableDecl, columns: List<String>, row: List<Any?>): List<Any?> =
        columns.mapIndexed { i, col ->
            val v = row[i]
            when (col) {
                "_id" -> (v as? Long)?.takeIf { it in 1..MAX_ID }
                    ?: throw ImportedDataException(DataProblem.WrongValue, "$table._id $v is outside 1..$MAX_ID")
                // 存储类型已经查过（整数或空），时间戳不另设范围
                "_created", "_updated" -> v
                else -> Values.fromStored(col, decl.columns.getValue(col), v).getOrElse {
                    throw ImportedDataException(DataProblem.WrongValue, "$table row ${row[0]}: ${it.message}")
                }
            }
        }

    private fun allowed(col: String, sqlType: String): String = when {
        col == "_id" -> "'integer'"
        sqlType == "INTEGER" -> "'integer', 'null'"
        sqlType == "REAL" -> "'real', 'integer', 'null'"
        else -> "'text', 'null'"
    }
}
