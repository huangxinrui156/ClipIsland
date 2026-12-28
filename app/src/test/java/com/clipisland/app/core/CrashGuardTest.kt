package com.clipisland.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashGuardTest {

    @Test
    fun blocksAutoStartWithinCooldownWindow() {
        assertTrue(CrashGuard.isInCrashCooldown(nowMs = 15_000L, lastCrashMs = 10_000L, cooldownMs = 10_000L))
        assertTrue(CrashGuard.isInCrashCooldown(nowMs = 19_999L, lastCrashMs = 10_000L, cooldownMs = 10_000L))
    }

    @Test
    fun allowsAutoStartAfterCooldownExpires() {
        assertFalse(CrashGuard.isInCrashCooldown(nowMs = 20_000L, lastCrashMs = 10_000L, cooldownMs = 10_000L))
        assertFalse(CrashGuard.isInCrashCooldown(nowMs = 50_000L, lastCrashMs = 10_000L, cooldownMs = 10_000L))
    }

    @Test
    fun allowsAutoStartWhenNeverCrashedOrClockSkewed() {
        assertFalse(CrashGuard.isInCrashCooldown(nowMs = 10_000L, lastCrashMs = 0L))
        assertFalse(CrashGuard.isInCrashCooldown(nowMs = 5_000L, lastCrashMs = 10_000L))
    }
}
