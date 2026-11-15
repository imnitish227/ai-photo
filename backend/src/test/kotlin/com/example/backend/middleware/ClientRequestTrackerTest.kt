package com.example.backend.middleware

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClientRequestTrackerTest {

    @Test
    fun testRequestsWithinLimitAreAllowed() {
        val tracker = ClientRequestTracker(limit = 3, windowMs = 1000)
        val now = 10000L

        // Allow up to limit (3 requests) at the same timestamp
        assertTrue(tracker.isAllowed(now))
        assertTrue(tracker.isAllowed(now))
        assertTrue(tracker.isAllowed(now))

        // Remaining should be 0
        assertEquals(0, tracker.getRemaining(now))

        // Fourth request at same timestamp should be rejected
        assertFalse(tracker.isAllowed(now))
    }

    @Test
    fun testWindowSlidingExpiryAllowsNewRequests() {
        val tracker = ClientRequestTracker(limit = 2, windowMs = 1000)
        val now = 10000L

        // Consume all capacity (2 requests)
        assertTrue(tracker.isAllowed(now))
        assertTrue(tracker.isAllowed(now))
        assertFalse(tracker.isAllowed(now)) // Over-limit

        // Shift clock by 500ms (still within window)
        assertFalse(tracker.isAllowed(now + 500))

        // Shift clock by 1000ms (at cutoff margin)
        // Requests made at `now` (10000L) are now strictly expired at or after 11000L 
        // since cutoff = (now + 1000) - 1000 = 10000L.
        // The list of requests is cleaned for anything < (now - windowMs), i.e., < 10000L.
        // Wait, cutoff of 11000L is 11000 - 1000 = 10000L.
        // The implementation has `removeIf { it < cutoff }`, which means < 10000L.
        // So at 11000L, elements with value 10000L are NOT smaller than 10000L, so they are not removed yet.
        // At 11001L, cutoff is 10001L. Users at 10000L are now < 10001L, so they GET cleaned up!
        // Let's verify this behavior and test it with 1001ms shift.
        
        // 1001ms shift
        assertTrue(tracker.isAllowed(now + 1001))
        assertEquals(1, tracker.getRemaining(now + 1001))
    }

    @Test
    fun testGetRemainingUpdatesDynamically() {
        val tracker = ClientRequestTracker(limit = 5, windowMs = 2000)
        val now = 20000L

        assertEquals(5, tracker.getRemaining(now))

        tracker.isAllowed(now)
        tracker.isAllowed(now)

        assertEquals(3, tracker.getRemaining(now))

        // Simulating 2001ms later. All entries at 20000L should be expired because < (22001 - 2000 = 2001L is not, < 20001L)
        assertEquals(5, tracker.getRemaining(now + 2001))
    }
}
