package com.wangzan101.mika.miniapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 桌面快捷方式的编号:同一个小应用每次都一样(再放一次是更新那一个、删了能按编号停用),不同小应用不撞。 */
class MiniAppShortcutsTest {
    @Test fun shortcutIdIsStable() {
        assertEquals("miniapp:ledger-3f9a", MiniAppShortcuts.shortcutId("ledger-3f9a"))
        assertEquals(MiniAppShortcuts.shortcutId("ledger-3f9a"), MiniAppShortcuts.shortcutId("ledger-3f9a"))
        assertNotEquals(MiniAppShortcuts.shortcutId("ledger-3f9a"), MiniAppShortcuts.shortcutId("ledger-3f9b"))
    }

    @Test fun fallbackIconUsesTheFirstLetter() {
        // 没有 icon.png 时画名字的第一个字;空名字用「小」
        assertEquals("记", MiniAppShortcuts.letter("记账本"))
        assertEquals("L", MiniAppShortcuts.letter(" ledger"))
        assertEquals("小", MiniAppShortcuts.letter("  "))
        // 表情等两个 char 的字不拆开
        assertEquals("📒", MiniAppShortcuts.letter("📒 账本"))
    }
}
