package io.legado.app.help.storage

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class BackupOutcomeTest {
    @Test fun backgroundUploadRequiresAnUnencryptedSuccessAndCurrentConsent() {
        for (status in BackupStatus.entries) {
            assertFalse(status.canUploadBackgrounds(encrypt = true))
            assertEquals(
                status == BackupStatus.SAVED || status == BackupStatus.UNCHANGED,
                status.canUploadBackgrounds(encrypt = false),
            )
        }
    }

    @Test fun failedProtectionCannotProducePlaintext() {
        assertThrows(BackupProtectionException::class.java) {
            protectBackupField { error("secret") }
        }.also { assertNull(it.cause) }
        assertThrows(BackupProtectionException::class.java) {
            protectBackupField { "" }
        }
    }

    @Test fun cloudPolicyChecksCredentialsBeforeSkipping() {
        assertEquals(BackupStatus.OFFLINE, cloudBlocker(false, true, true, "pwd"))
        assertEquals(BackupStatus.UNAUTHORIZED, cloudBlocker(true, false, true, "pwd"))
        assertEquals(BackupStatus.PASSWORD_REQUIRED, cloudBlocker(true, true, true, " "))
        assertNull(cloudBlocker(true, true, false, null))
        val old = BackupManifest()
        val encrypted = old.copy(encrypted = true, protectionId = "A")
        assertFalse(encrypted.matchesCloud(old))
        assertFalse(encrypted.matchesCloud(encrypted.copy(protectionId = "B")))
        assertTrue(encrypted.matchesCloud(encrypted))
        assertFalse(BackupStatus.OFFLINE.success)
        assertTrue(BackupStatus.UNCHANGED.success)
    }

    @Test fun partialFailureAndRetryOnlyCloud() = runTest {
        var packages = 0
        var copies = 0
        var cleanups = 0
        suspend fun run(local: Boolean) = runBackupTargets(
            local, true, true,
            prepare = { packages++ },
            localCopy = { copies++ },
            cloudCopy = { BackupStatus.OFFLINE },
            cleanup = { cleanups++ },
        )
        assertEquals(BackupResult(BackupStatus.SAVED, BackupStatus.OFFLINE), run(true))
        assertEquals(BackupResult(BackupStatus.SKIPPED, BackupStatus.OFFLINE), run(false))
        assertEquals(2, packages)
        assertEquals(1, copies)
        assertEquals(2, cleanups)
    }

    @Test fun failedPreparationAndCancellationCleanWorkspace() = runTest {
        var cleanups = 0
        suspend fun run(error: Exception) = runBackupTargets(
            true, true, true,
            prepare = { throw error },
            localCopy = { fail() },
            cloudCopy = { throw AssertionError() },
            cleanup = { cleanups++ },
        )
        val result = run(BackupProtectionException())
        assertEquals(BackupStatus.PROTECTION_FAILED, result.local)
        assertEquals(BackupStatus.PROTECTION_FAILED, result.cloud)
        try {
            run(CancellationException())
            fail()
        } catch (_: CancellationException) {
            assertEquals(2, cleanups)
        }
    }

    @Test fun independentScopesPreserveLocalSuccessOnRejectedUpload() = runTest {
        val scopes = mutableListOf<BackupSelectorConfig.Scope>()
        val result = runBackupTargets(
            true, true, false,
            prepare = { scopes.add(it) },
            localCopy = {},
            cloudCopy = { throw io.legado.app.lib.webdav.WebDavUnauthorizedException() },
            cleanup = {},
        )
        assertEquals(listOf(BackupSelectorConfig.Scope.Local, BackupSelectorConfig.Scope.WebDav), scopes)
        assertEquals(BackupResult(BackupStatus.SAVED, BackupStatus.UNAUTHORIZED), result)
    }
}
