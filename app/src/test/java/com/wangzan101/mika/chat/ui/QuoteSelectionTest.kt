package com.wangzan101.mika.chat.ui

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 选区切片:从选中范围切出文字;空的(没有范围、范围重合、切出来全是空白)返回 null。 */
class QuoteSelectionTest {
    @Test fun slicesTheSelectedText() {
        assertEquals("bc", sliceSelection("abcde", TextRange(1, 3)))
        assertEquals("abcde", sliceSelection("abcde", TextRange(0, 5)))
        assertEquals("x", sliceSelection("  x  ", TextRange(0, 5)))
    }

    @Test fun blankOrCollapsedSelectionIsNull() {
        assertNull(sliceSelection("abc", null))
        assertNull(sliceSelection("abc", TextRange(2, 2)))
        assertNull(sliceSelection("abc", TextRange(1, 1)))
        assertNull(sliceSelection("   ", TextRange(0, 3)))
    }
}
