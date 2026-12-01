package com.wangzan101.mika.miniapp

import android.database.Cursor
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteCursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteProgram
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.OperationCanceledException
import com.wangzan101.mika.core.miniapp.SqlDb
import com.wangzan101.mika.core.miniapp.SqlOpener
import com.wangzan101.mika.core.miniapp.SqlRows
import com.wangzan101.mika.core.miniapp.SqlTimeout
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * 系统 SQLite 上的 [SqlDb]。和 JVM 测试用的 JdbcSqlDb 一样：同一时刻只有一个线程用这个库，
 * 事务期间别的线程等着（锁可重入，tx 嵌套和事务里的 exec/query 不会卡住自己），内层 tx 直接并进外层。
 *
 * 读写库打开时带 WAL；只读库用 OPEN_READONLY（写不进去由连接保证）。都不建 android_metadata
 * （NO_LOCALIZED_COLLATORS），库里只有小应用自己的表；外键是系统 SQLite 的默认值：关。
 */
class AndroidSqlDb(file: File, private val readOnly: Boolean) : SqlDb {
    private val lock = ReentrantLock()
    private var txDepth = 0
    private val db: SQLiteDatabase = SQLiteDatabase.openDatabase(
        file.absolutePath, null,
        SQLiteDatabase.NO_LOCALIZED_COLLATORS or if (readOnly) SQLiteDatabase.OPEN_READONLY
        else SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.ENABLE_WRITE_AHEAD_LOGGING,
    )

    /**
     * INSERT/UPDATE/DELETE/REPLACE 返回改动的行数；其余返回 0。可能带结果行的（PRAGMA、SELECT、VACUUM、WITH…）
     * 经游标跑完——系统的 execSQL 碰到结果行会报错。
     */
    override fun exec(sql: String, args: List<Any?>): Int = lock.withLock {
        when (DatabaseUtils.getSqlStatementType(sql)) {
            DatabaseUtils.STATEMENT_UPDATE -> db.compileStatement(sql).use { st ->
                bind(st, args)
                st.executeUpdateDelete()
            }
            DatabaseUtils.STATEMENT_SELECT, DatabaseUtils.STATEMENT_PRAGMA, DatabaseUtils.STATEMENT_OTHER -> {
                cursor(sql, args, null).use { it.count }
                0
            }
            else -> db.compileStatement(sql).use { st ->
                bind(st, args)
                st.execute()
                0
            }
        }
    }

    override fun query(sql: String, args: List<Any?>, maxRows: Int, timeoutMs: Long?): SqlRows = lock.withLock {
        val signal = timeoutMs?.let { CancellationSignal() }
        val fire = signal?.let { s -> Runnable { s.cancel() } }
        if (fire != null) TIMER.postDelayed(fire, timeoutMs!!)
        try {
            cursor(sql, args, signal).use { c ->
                val columns = c.columnNames.toList()
                // getCount 走完整个结果：总行数照算，只留前 maxRows 行
                val total = c.count
                val rows = ArrayList<List<Any?>>(minOf(total, maxRows))
                while (rows.size < maxRows && c.moveToNext()) rows += columns.indices.map { value(c, it) }
                SqlRows(columns, rows, total)
            }
        } catch (_: OperationCanceledException) {
            throw SqlTimeout()
        } finally {
            fire?.let(TIMER::removeCallbacks)
        }
    }

    override fun <T> tx(block: () -> T): T = lock.withLock {
        if (txDepth > 0) return block()
        db.beginTransactionNonExclusive()
        txDepth++
        try {
            val result = block()
            db.setTransactionSuccessful()
            result
        } finally {
            txDepth--
            db.endTransaction()
        }
    }

    override fun vacuumInto(target: File) = lock.withLock {
        check(txDepth == 0) { "vacuumInto inside a transaction" }
        if (VACUUM_INTO) {
            exec("VACUUM INTO ?", listOf(target.absolutePath))
            return@withLock
        }
        // 安卓 10 的 SQLite 是 3.22，没有 VACUUM INTO（3.27 起）：写回主库后拷文件。拿着锁，这个连接不会写；
        // 有读者挡着没能全部写回时不拷（拷出来会缺最近的写入）
        val busy = db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { c -> c.moveToFirst() && c.getInt(0) != 0 }
        check(!busy) { "the database is busy; try the snapshot again" }
        require(!target.exists() || target.length() == 0L) { "$target already exists" }
        File(db.path).copyTo(target, overwrite = true)
    }

    override fun checkpoint() {
        exec("PRAGMA wal_checkpoint(TRUNCATE)")
    }

    override fun close() = lock.withLock { db.close() }

    /** 带类型绑定参数的游标：系统的 rawQuery 只收字符串参数，这里在游标工厂里逐个按类型绑。 */
    private fun cursor(sql: String, args: List<Any?>, signal: CancellationSignal?): Cursor =
        db.rawQueryWithFactory({ _, driver, table, query ->
            bind(query, args)
            SQLiteCursor(driver, table, query)
        }, sql, null, "", signal)

    private fun bind(p: SQLiteProgram, args: List<Any?>) {
        args.forEachIndexed { i, v ->
            val at = i + 1
            when (v) {
                null -> p.bindNull(at)
                is Boolean -> p.bindLong(at, if (v) 1 else 0)
                is Long -> p.bindLong(at, v)
                is Int, is Short, is Byte -> p.bindLong(at, (v as Number).toLong())
                is Double -> p.bindDouble(at, v)
                is Float -> p.bindDouble(at, v.toDouble())
                is ByteArray -> p.bindBlob(at, v)
                else -> p.bindString(at, v.toString())
            }
        }
    }

    /** 值只有 Long、Double、String、ByteArray、null，和 JdbcSqlDb 一致。 */
    private fun value(c: Cursor, i: Int): Any? = when (c.getType(i)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> c.getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> c.getDouble(i)
        Cursor.FIELD_TYPE_BLOB -> c.getBlob(i)
        else -> c.getString(i)
    }

    private companion object {
        /** 所有库共用的超时线程：到点 cancel() 查询的 CancellationSignal。 */
        val TIMER: Handler by lazy { Handler(HandlerThread("miniapp-sql-timeout").apply { start() }.looper) }

        /** 系统 SQLite 有没有 VACUUM INTO（3.27 起）。 */
        val VACUUM_INTO: Boolean by lazy {
            val v = SQLiteDatabase.create(null).use { db ->
                db.rawQuery("SELECT sqlite_version()", null).use { c -> c.moveToFirst(); c.getString(0) }
            }
            val (major, minor) = v.split('.').map { it.toIntOrNull() ?: 0 } + listOf(0, 0)
            major > 3 || (major == 3 && minor >= 27)
        }
    }
}

/** App 里打开小应用库的入口（[com.wangzan101.mika.core.miniapp.MiniAppStore] 用它）。 */
object AndroidSqlOpener : SqlOpener {
    override fun open(file: File, readOnly: Boolean): SqlDb = AndroidSqlDb(file, readOnly)
}

/**
 * 真机上对 [AndroidSqlOpener] 跑一遍 core testFixtures 里 `SqlDbContract` 的断言（App 里没有 JUnit，
 * 用例名一一对应，改那边要一起改这里）。每个用例一个新目录；返回失败项，空列表即全部通过。
 */
internal object AndroidSqlSelfTest {
    private class Failed(message: String) : Exception(message)

    private fun check(ok: Boolean, what: () -> String) {
        if (!ok) throw Failed(what())
    }

    private fun eq(expected: Any?, actual: Any?) = check(expected == actual) { "expected $expected but was $actual" }

    private inline fun throws(block: () -> Unit): Throwable? = try {
        block()
        null
    } catch (e: Throwable) {
        e
    }

    fun run(dir: File, opener: SqlOpener = AndroidSqlOpener): List<String> {
        fun db(d: File, name: String = "app.db", readOnly: Boolean = false) = opener.open(d.resolve(name), readOnly)
        val cases = listOf<Pair<String, (File) -> Unit>>(
            "roundTripsTypes" to { d ->
                db(d).use { db ->
                    db.exec("CREATE TABLE t (i INTEGER, r REAL, s TEXT, n TEXT, b BLOB)")
                    eq(1, db.exec("INSERT INTO t VALUES (?, ?, ?, ?, ?)", listOf(42L, 1.5, "你好", null, byteArrayOf(1, 2))))
                    db.exec("INSERT INTO t (i) VALUES (7)")
                    val r = db.query("SELECT i, r, s, n, b FROM t ORDER BY rowid")
                    eq(listOf("i", "r", "s", "n", "b"), r.columns)
                    eq(listOf(42L, 1.5, "你好", null), r.rows[0].take(4))
                    check((r.rows[0][4] as? ByteArray)?.contentEquals(byteArrayOf(1, 2)) == true) { "blob was ${r.rows[0][4]}" }
                    eq(7L, r.rows[1][0])
                    eq(2, r.total)
                }
            },
            "txRollsBackOnThrow" to { d ->
                db(d).use { db ->
                    db.exec("CREATE TABLE t (x INTEGER)")
                    val e = throws {
                        db.tx {
                            db.exec("INSERT INTO t VALUES (1)")
                            db.tx { db.exec("INSERT INTO t VALUES (2)") }
                            error("boom")
                        }
                    }
                    check(e is IllegalStateException) { "expected IllegalStateException but was $e" }
                    eq(listOf(listOf<Any?>(0L)), db.query("SELECT count(*) FROM t").rows)
                    eq(3, db.tx { db.exec("INSERT INTO t VALUES (3)"); 3 })
                    eq(listOf(listOf<Any?>(1L)), db.query("SELECT count(*) FROM t").rows)
                }
            },
            "opensInWalWithForeignKeysOff" to { d ->
                db(d).use { db ->
                    eq("wal", db.query("PRAGMA journal_mode").rows.single().single())
                    eq(0L, db.query("PRAGMA foreign_keys").rows.single().single())
                }
            },
            "readOnlyRejectsWrites" to { d ->
                db(d).use { it.exec("CREATE TABLE t (x INTEGER)"); it.exec("INSERT INTO t VALUES (1)") }
                db(d, readOnly = true).use { db ->
                    eq(listOf(listOf<Any?>(1L)), db.query("SELECT x FROM t").rows)
                    check(throws { db.exec("INSERT INTO t VALUES (2)") } is Exception) { "read-only connection accepted a write" }
                }
                db(d).use { eq(1, it.query("SELECT x FROM t").total) }
            },
            "maxRowsKeepsTotal" to { d ->
                db(d).use { db ->
                    db.exec("CREATE TABLE t (x INTEGER)")
                    db.tx { repeat(120) { db.exec("INSERT INTO t VALUES (?)", listOf(it)) } }
                    val r = db.query("SELECT x FROM t ORDER BY x", maxRows = 50)
                    eq(50, r.rows.size)
                    eq(120, r.total)
                    eq(49L, r.rows.last().single())
                }
            },
            "timeoutThrowsSqlTimeout" to { d ->
                db(d).use { db ->
                    val sql = "WITH RECURSIVE c(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM c WHERE x < 1000000000) SELECT count(*) FROM c"
                    val start = System.nanoTime()
                    val e = throws { db.query(sql, timeoutMs = 200) }
                    check(e is SqlTimeout) { "expected SqlTimeout but was $e" }
                    val ms = (System.nanoTime() - start) / 1_000_000
                    check(ms < 1500) { "took $ms ms" }
                    eq(listOf(listOf<Any?>(1L)), db.query("SELECT 1").rows)
                }
            },
            "vacuumIntoCopies" to { d ->
                db(d).use { db ->
                    db.exec("CREATE TABLE t (x TEXT)")
                    db.exec("INSERT INTO t VALUES ('a')")
                    db.checkpoint()
                    db.vacuumInto(d.resolve("snap.db"))
                }
                db(d, "snap.db", readOnly = true).use { eq(listOf(listOf<Any?>("a")), it.query("SELECT x FROM t").rows) }
            },
            "vacuumAndPragmaRunThroughExec" to { d ->
                db(d).use { db ->
                    db.exec("CREATE TABLE t (x TEXT)")
                    db.exec("INSERT INTO t VALUES ('a')")
                    db.exec("DELETE FROM t")
                    db.exec("INSERT INTO t VALUES ('b')")
                    db.exec("VACUUM")
                    db.exec("PRAGMA wal_checkpoint(TRUNCATE)")
                    eq(listOf(listOf<Any?>("b")), db.query("SELECT x FROM t").rows)
                }
            },
        )
        dir.deleteRecursively()
        return cases.mapNotNull { (name, case) ->
            val d = dir.resolve(name).apply { mkdirs() }
            try {
                case(d)
                null
            } catch (e: Throwable) {
                "$name: ${if (e is Failed) e.message else e.toString()}"
            } finally {
                d.deleteRecursively()
            }
        }.also { dir.deleteRecursively() }
    }
}
