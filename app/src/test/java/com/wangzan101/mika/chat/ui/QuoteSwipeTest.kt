package com.wangzan101.mika.chat.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteSwipeTest {
    @Test
    fun shortAndOppositeDragsStayIdle() {
        val swipe = QuoteSwipe(room = 200f)
        assertFalse(swipe.update(-90f, released = false))
        assertEquals(0f, swipe.progress, 0f)
        assertFalse(swipe.update(63f, released = true))
        assertFalse(swipe.shouldQuote)
    }

    @Test
    fun onlyFirstCrossingVibratesEvenWhenMovingBackAndForth() {
        val swipe = QuoteSwipe(room = 200f)
        assertTrue(swipe.update(64f, released = false))
        assertFalse(swipe.shouldQuote)
        assertFalse(swipe.update(70f, released = false))
        assertFalse(swipe.update(63f, released = false))
        assertTrue(swipe.progress < 1f)
        assertFalse(swipe.update(65f, released = true))
        assertTrue(swipe.shouldQuote)
    }

    @Test
    fun finalPositionDecidesAndNextGestureCanVibrateAgain() {
        val swipe = QuoteSwipe(room = 200f)
        assertTrue(swipe.update(180f, released = false))
        swipe.update(60f, released = true)
        assertFalse(swipe.shouldQuote)

        val next = QuoteSwipe(room = 200f)
        assertTrue(next.update(64f, released = true))
        assertTrue(next.shouldQuote)
    }

    @Test
    fun shortReplyLeavesRoomToReleaseButStillRequiresDeliberateDrag() {
        val short = QuoteSwipe(room = 52f)
        short.update(44f, released = true)
        assertTrue(short.shouldQuote)
        val nearEdge = QuoteSwipe(room = 36f)
        nearEdge.update(31f, released = true)
        assertFalse(nearEdge.shouldQuote)
    }
}
