package com.wangzan101.mika.miniapp

import com.wangzan101.mika.core.miniapp.JdbcOpener
import com.wangzan101.mika.core.miniapp.JdbcSqlDb
import com.wangzan101.mika.core.miniapp.SqlDb
import com.wangzan101.mika.core.miniapp.SqlDbContract
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * 库契约在 app 的单测里也能编译、跑通（JdbcSqlDb）。AndroidSqlDb 要真机的系统 SQLite，
 * 由开发者菜单的「小应用库自检」在手机上跑同样的断言。
 */
class SqlContractTest : SqlDbContract() {
    override fun open(file: File, readOnly: Boolean): SqlDb = JdbcSqlDb(file, readOnly)

    /** 真机自检里抄的那份断言本身没抄错：拿 JdbcSqlDb 跑也全过。 */
    @Test fun deviceSelfTestPassesOnJdbc() {
        assertEquals(emptyList<String>(), AndroidSqlSelfTest.run(tmp.newFolder("selftest"), JdbcOpener))
    }
}
