package dev.patchbay.core.lock

import kotlin.test.Test
import kotlin.test.assertEquals

class LockAfterTest {
    @Test
    fun theAppAsksAgainOnlyAfterTheChosenTimeAway() {
        for ((choice, stillOpen) in listOf(LockAfter.ONE_MINUTE to 59_999L, LockAfter.FIFTEEN_MINUTES to 899_999L, LockAfter.ONE_HOUR to 3_599_999L, LockAfter.SENSITIVE_ONLY to 59_999L)) {
            var now = 0L
            val lock = AppLock(clock = { now }).apply { use(choice) }
            assertEquals(AppLock.State.LOCKED, lock.state.value, "always locked at start, whatever was chosen")
            lock.unlocked()
            lock.onBackground(); now += stillOpen; lock.onForeground()
            assertEquals(AppLock.State.UNLOCKED, lock.state.value, choice.name)
            lock.onBackground(); now += stillOpen + 1; lock.onForeground()
            assertEquals(AppLock.State.LOCKED, lock.state.value, choice.name)
        }
    }

    @Test
    fun anUnknownOrMissingChoiceIsTheStrictestTime() {
        for (n in listOf(null, "", "NEVER", "one_hour")) assertEquals(LockAfter.ONE_MINUTE, LockAfter.fromName(n))
        for (c in LockAfter.entries) assertEquals(c, LockAfter.fromName(c.name))
    }
}
