package com.wangzan101.mika.core.miniapp

import com.wangzan101.mika.core.miniapp.MiniAppSamples.LEDGER_JSON
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.ZoneOffset

/** 导入包里的 data.db（设计稿 §12.2 第 3 步）：别人给的库先查能不能用，再按清单把行拷进新库，来源一律 import。 */
class ImportedDataTest {
    @get:Rule val tmp = TemporaryFolder()

    private val ledger = parseManifest(LEDGER_JSON).getOrThrow()

    /** 一个正常导出的库：记 3 行，经 [MiniAppPackage.exportData] 拷出来。 */
    private fun exported(): File {
        val live = tmp.root.resolve("live.db")
        val out = tmp.root.resolve("export.db")
        JdbcOpener.open(live, false).use { db ->
            SchemaSql.init(db, ledger)
            val engine = ActionEngine(db, ledger, { 1_800_000_000_000L }, ZoneOffset.UTC)
            listOf(12, 30, 7).forEach { engine.run("add", buildJsonObject { put("amount", it); put("note", "n$it") }, "mika:run-1") }
            MiniAppPackage.exportData(db, out, JdbcOpener)
        }
        return out
    }

    /** 一个按 [sql] 手工建的库。 */
    private fun handMade(vararg sql: String): File = tmp.root.resolve("hand-${System.nanoTime()}.db").also { f ->
        JdbcOpener.open(f, false).use { db -> sql.forEach { db.exec(it) } }
    }

    private fun unusable(file: File, part: String) {
        val r = ImportedData.check(file, ledger, JdbcOpener)
        assertTrue("expected unusable, got $r", r is DataCheck.Unusable)
        val reason = (r as DataCheck.Unusable).reason
        assertTrue("reason \"$reason\" should mention \"$part\"", part in reason)
    }

    private val entriesTable = SchemaSql.createTable("entries", ledger.tables.getValue("entries"))

    @Test fun exportedDataIsUsable() {
        val r = ImportedData.check(exported(), ledger, JdbcOpener)
        assertEquals(DataCheck.Usable(mapOf("entries" to 3)), r)
        assertEquals(3, (r as DataCheck.Usable).total)
    }

    @Test fun notADatabaseIsUnusable() {
        val f = tmp.root.resolve("junk.db").also { it.writeBytes("this is not sqlite at all".repeat(200).toByteArray()) }
        unusable(f, "SQLite")
    }

    @Test fun missingTableIsUnusable() = unusable(handMade("CREATE TABLE other (x TEXT)"), "entries")

    @Test fun viewInPlaceOfTableIsUnusable() =
        unusable(handMade("CREATE VIEW entries AS WITH RECURSIVE c(x) AS (SELECT 1 UNION ALL SELECT x + 1 FROM c) SELECT x FROM c"), "plain table")

    @Test fun missingOrRetypedColumnIsUnusable() {
        unusable(handMade(entriesTable.replace(", \"note\" TEXT", "")), "entries.note")
        unusable(handMade(entriesTable.replace("\"amount\" INTEGER", "\"amount\" TEXT")), "entries.amount")
        unusable(handMade(entriesTable.replace("_source TEXT, ", "")), "entries._source")
    }

    @Test fun valuesOfTheWrongKindAreUnusable() {
        unusable(handMade(entriesTable, "INSERT INTO entries (_id, amount) VALUES (1, 'lots')"), "wrong type")
        unusable(handMade(entriesTable, "INSERT INTO entries (_id, note) VALUES (1, x'00ff')"), "wrong type")
    }

    @Test fun copyKeepsRowsAndIdsAndMarksThemImported() {
        val target = tmp.root.resolve("new.db")
        JdbcOpener.open(target, false).use { db ->
            SchemaSql.init(db, ledger)
            assertEquals(3, ImportedData.copy(exported(), db, ledger, JdbcOpener))
            val rows = db.query("SELECT _id, amount, note, _source FROM entries ORDER BY _id").rows
            assertEquals(listOf(listOf<Any?>(1L, 1200L, "n12", "import"), listOf<Any?>(2L, 3000L, "n30", "import"), listOf<Any?>(3L, 700L, "n7", "import")), rows)
            // 不带变化记录：撤销编号从头算，拷进来的行没有能撤的批次
            assertEquals(0L, db.query("SELECT count(*) FROM _mika_log").rows.single().single())
            // 之后新记的行接着最大的 _id 往下排
            ActionEngine(db, ledger, { 1_800_000_000_000L }, ZoneOffset.UTC).run("add", buildJsonObject { put("amount", 1) }, "user")
            assertEquals(4L, db.query("SELECT max(_id) FROM entries").rows.single().single())
        }
    }

    @Test fun copyTakesOnlyTheRowsNotTheSchemaTricks() {
        // 来源库里自带的触发器、多出来的表和列、自称来自 Mika 的来源标记，都不该进新库
        val source = handMade(
            entriesTable.replace("\"note\" TEXT", "\"note\" TEXT, \"extra\" TEXT"),
            "CREATE TABLE secrets (x TEXT)",
            "INSERT INTO entries (_id, _created, _updated, _source, amount, note, extra) VALUES (5, 1, 1, 'mika:run-9', 100, 'a', 'zzz')",
            "CREATE TRIGGER wipe AFTER INSERT ON entries BEGIN DELETE FROM entries; END",
        )
        val target = tmp.root.resolve("new.db")
        JdbcOpener.open(target, false).use { db ->
            SchemaSql.init(db, ledger)
            assertEquals(1, ImportedData.copy(source, db, ledger, JdbcOpener))
            assertEquals(listOf(listOf<Any?>(5L, "import")), db.query("SELECT _id, _source FROM entries").rows)
            val names = db.query("SELECT name FROM sqlite_master WHERE type IN ('table', 'trigger')").rows.map { it.single() }
            assertTrue(names.toString(), "secrets" !in names && "wipe" !in names)
            assertEquals(0, db.query("PRAGMA table_info(\"entries\")").rows.count { it[1] == "extra" })
        }
    }

    @Test fun copyRefusesUnusableData() {
        val target = tmp.root.resolve("new.db")
        JdbcOpener.open(target, false).use { db ->
            SchemaSql.init(db, ledger)
            assertThrows(IllegalArgumentException::class.java) {
                ImportedData.copy(handMade("CREATE TABLE other (x TEXT)"), db, ledger, JdbcOpener)
            }
            assertEquals(0L, db.query("SELECT count(*) FROM entries").rows.single().single())
        }
    }
}
