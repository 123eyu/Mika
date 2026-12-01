package com.wangzan101.mika.core.miniapp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * [SqlDb] 的契约：值类型归一、事务回滚、WAL 与外键、只读、截断计数、超时、VACUUM INTO、事务外 VACUUM。
 * JVM 上 [JdbcSqlDb] 继承它跑（core 与 app 的单测）；App 里的 AndroidSqlDb 在真机上由开发者菜单的
 * 「小应用库自检」跑同样的断言（那边没有 JUnit，用例名与这里一一对应，改这里要一起改那边）。
 */
abstract class SqlDbContract {
    @get:Rule val tmp = TemporaryFolder()

    /** 按文件打开一个库，[readOnly] 的连接写不进去。 */
    abstract fun open(file: File, readOnly: Boolean): SqlDb

    private fun open(readOnly: Boolean = false) = open(tmp.root.resolve("app.db"), readOnly)

    @Test fun roundTripsTypes() = open().use { db ->
        db.exec("CREATE TABLE t (i INTEGER, r REAL, s TEXT, n TEXT, b BLOB)")
        assertEquals(1, db.exec("INSERT INTO t VALUES (?, ?, ?, ?, ?)", listOf(42L, 1.5, "你好", null, byteArrayOf(1, 2))))
        // 小整数在 JDBC 里读出来是 Integer，这里要归一成 Long
        db.exec("INSERT INTO t (i) VALUES (7)")
        val r = db.query("SELECT i, r, s, n, b FROM t ORDER BY rowid")
        assertEquals(listOf("i", "r", "s", "n", "b"), r.columns)
        assertEquals(listOf(42L, 1.5, "你好", null), r.rows[0].take(4))
        assertArrayEquals(byteArrayOf(1, 2), r.rows[0][4] as ByteArray)
        assertEquals(7L, r.rows[1][0])
        assertEquals(2, r.total)
    }

    @Test fun txRollsBackOnThrow() = open().use { db ->
        db.exec("CREATE TABLE t (x INTEGER)")
        assertThrows(IllegalStateException::class.java) {
            db.tx {
                db.exec("INSERT INTO t VALUES (1)")
                // 内层直接并进外层，外层抛出时一起回滚
                db.tx { db.exec("INSERT INTO t VALUES (2)") }
                error("boom")
            }
        }
        assertEquals(listOf(listOf<Any?>(0L)), db.query("SELECT count(*) FROM t").rows)
        assertEquals(3, db.tx { db.exec("INSERT INTO t VALUES (3)"); 3 })
        assertEquals(listOf(listOf<Any?>(1L)), db.query("SELECT count(*) FROM t").rows)
    }

    @Test fun opensInWalWithForeignKeysOff() = open().use { db ->
        assertEquals("wal", db.query("PRAGMA journal_mode").rows.single().single())
        assertEquals(0L, db.query("PRAGMA foreign_keys").rows.single().single())
    }

    @Test fun readOnlyRejectsWrites() {
        open().use { it.exec("CREATE TABLE t (x INTEGER)"); it.exec("INSERT INTO t VALUES (1)") }
        open(readOnly = true).use { db ->
            assertEquals(listOf(listOf<Any?>(1L)), db.query("SELECT x FROM t").rows)
            assertThrows(Exception::class.java) { db.exec("INSERT INTO t VALUES (2)") }
        }
        open().use { assertEquals(1, it.query("SELECT x FROM t").total) }
    }

    @Test fun maxRowsKeepsTotal() = open().use { db ->
        db.exec("CREATE TABLE t (x INTEGER)")
        db.tx { repeat(120) { db.exec("INSERT INTO t VALUES (?)", listOf(it)) } }
        val r = db.query("SELECT x FROM t ORDER BY x", maxRows = 50)
        assertEquals(50, r.rows.size)
        assertEquals(120, r.total)
        assertEquals(49L, r.rows.last().single())
    }

    @Test fun timeoutThrowsSqlTimeout() = open().use { db ->
        val sql = "WITH RECURSIVE c(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM c WHERE x < 1000000000) SELECT count(*) FROM c"
        val start = System.nanoTime()
        assertThrows(SqlTimeout::class.java) { db.query(sql, timeoutMs = 200) }
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $ms ms", ms < 1500)
        // 中断过的连接照常能用
        assertEquals(listOf(listOf<Any?>(1L)), db.query("SELECT 1").rows)
    }

    @Test fun vacuumIntoCopies() {
        val copy = tmp.root.resolve("snap.db")
        open().use { db ->
            db.exec("CREATE TABLE t (x TEXT)")
            db.exec("INSERT INTO t VALUES ('a')")
            db.checkpoint()
            db.vacuumInto(copy)
        }
        open(copy, readOnly = true).use { assertEquals(listOf(listOf<Any?>("a")), it.query("SELECT x FROM t").rows) }
    }

    /** 导出时在拷出来的库上最后跑一次 VACUUM（事务外）；带结果行的 PRAGMA 也能经 exec 跑。 */
    @Test fun vacuumAndPragmaRunThroughExec() = open().use { db ->
        db.exec("CREATE TABLE t (x TEXT)")
        db.exec("INSERT INTO t VALUES ('a')")
        db.exec("DELETE FROM t")
        db.exec("INSERT INTO t VALUES ('b')")
        // 返回值不比：sqlite-jdbc 对 VACUUM 报的是上一条写入的改动行数
        db.exec("VACUUM")
        db.exec("PRAGMA wal_checkpoint(TRUNCATE)")
        assertEquals(listOf(listOf<Any?>("b")), db.query("SELECT x FROM t").rows)
    }
}
