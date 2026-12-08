package io.legado.app.help.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 检查更新限流提示与冷却策略的单测。
 * 时间由用例显式传入，避免依赖真实时钟造成不稳定。
 */
class UpdateCheckPolicyTest {

    private val now = 1_796_697_600_000L

    @Test
    fun rateLimitTimeFormatsFutureResetInLocalTime() {
        val resetSeconds = now / 1000 + 3600
        val expected = Instant.ofEpochMilli(resetSeconds * 1000)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))

        assertEquals(expected, UpdateErrorHint.rateLimitTime(resetSeconds, now))
    }

    @Test
    fun rateLimitTimeReturnsNullWhenResetMissing() {
        assertNull(UpdateErrorHint.rateLimitTime(null, now))
    }

    @Test
    fun rateLimitTimeReturnsNullWhenResetAlreadyPassed() {
        assertNull(UpdateErrorHint.rateLimitTime(now / 1000 - 60, now))
        assertNull(UpdateErrorHint.rateLimitTime(now / 1000, now))
    }

    @Test
    fun throttleAllowsFirstCheck() {
        assertTrue(UpdateCheckThrottle.shouldRequest(now, 0, false))
        assertTrue(UpdateCheckThrottle.shouldRequest(now, 0, true))
    }

    @Test
    fun throttleBlocksRecentSuccessfulCheck() {
        assertFalse(
            UpdateCheckThrottle.shouldRequest(
                now + UpdateCheckThrottle.SUCCESS_COOLDOWN_MS - 1,
                now,
                false,
            )
        )
        assertTrue(
            UpdateCheckThrottle.shouldRequest(
                now + UpdateCheckThrottle.SUCCESS_COOLDOWN_MS,
                now,
                false,
            )
        )
    }

    @Test
    fun throttleUsesShorterCooldownAfterFailure() {
        assertFalse(
            UpdateCheckThrottle.shouldRequest(
                now + UpdateCheckThrottle.FAILURE_COOLDOWN_MS - 1,
                now,
                true,
            )
        )
        assertTrue(
            UpdateCheckThrottle.shouldRequest(
                now + UpdateCheckThrottle.FAILURE_COOLDOWN_MS,
                now,
                true,
            )
        )
    }

    @Test
    fun throttleTreatsFutureAttemptAsTooSoon() {
        assertFalse(UpdateCheckThrottle.shouldRequest(now - 1, now, false))
    }

    @Test
    fun rateLimitResponseUsesResetTime() {
        val resetSeconds = now / 1000 + 3600
        val time = Instant.ofEpochMilli(resetSeconds * 1000)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))

        val message = UpdateHttpError.format(403, resetSeconds, "", now)

        assertEquals("请求过于频繁，请于 $time 后重试", message)
    }

    @Test
    fun rateLimitResponseWithoutUsableResetFallsBack() {
        assertEquals("请求过于频繁，请稍后再试", UpdateHttpError.format(403, null, "API rate limit exceeded", now))
        assertEquals("请求过于频繁，请稍后再试", UpdateHttpError.format(403, now / 1000 - 60, "", now))
    }

    @Test
    fun nonRateLimitErrorKeepsStatusCode() {
        assertEquals("获取新版本出错(500)", UpdateHttpError.format(500, null, "", now))
        assertEquals("获取新版本出错(404)", UpdateHttpError.format(404, null, "not found", now))
        assertEquals("获取新版本出错(403)", UpdateHttpError.format(403, null, "forbidden", now))
    }

    @Test
    fun exhaustedQuotaWithoutResetHeaderStillReportsRateLimit() {
        assertEquals(
            "请求过于频繁，请稍后再试",
            UpdateHttpError.format(403, null, "", now, rateLimited = true)
        )
    }
}
