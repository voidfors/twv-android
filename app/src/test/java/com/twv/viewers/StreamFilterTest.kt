package com.twv.viewers

import org.junit.Assert.*
import org.junit.Test

class StreamFilterTest {
    private fun item(viewers: Int, followers: Int? = null) =
        StreamItem("l", "L", null, "", null, viewers, null, followers)

    @Test fun emptyFilterAcceptsEverything() {
        val f = StreamFilter()
        assertTrue(f.isEmpty)
        assertFalse(f.hasLimits)
        assertTrue(f.accepts(item(0)))
    }

    @Test fun viewerLimitsAreInclusive() {
        val f = StreamFilter(minViewers = 10, maxViewers = 100)
        assertFalse(f.accepts(item(9)))
        assertTrue(f.accepts(item(10)))
        assertTrue(f.accepts(item(100)))
        assertFalse(f.accepts(item(101)))
    }

    @Test fun unknownFollowersFailOnlyWhenLimited() {
        assertTrue(StreamFilter(minViewers = 1).accepts(item(5, followers = null)))
        val f = StreamFilter(minFollowers = 100, maxFollowers = 1000)
        assertTrue(f.needsFollowers)
        assertFalse(f.accepts(item(5, followers = null)))
        assertFalse(f.accepts(item(5, followers = 99)))
        assertTrue(f.accepts(item(5, followers = 500)))
        assertFalse(f.accepts(item(5, followers = 1001)))
    }

    @Test fun tabBuildsFilterWithGlobalLanguages() {
        val tab = StreamTab("t", "T", listOf("IRL"), minViewers = 5, maxFollowers = 10)
        val f = tab.toFilter(setOf("ru"))
        assertEquals(setOf("ru"), f.languages)
        assertEquals(listOf("IRL"), f.tags)
        assertEquals(5, f.minViewers)
        assertEquals(10, f.maxFollowers)
    }
}
