package io.legado.app.help.storage

import io.legado.app.lib.webdav.WebDavUnauthorizedException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

enum class BackupStatus(val success: Boolean = false) {
    SKIPPED, SAVED(true), ENCRYPTED(true), UNCHANGED(true), UNCHANGED_ENCRYPTED(true), OFFLINE, UNAUTHORIZED,
    PASSWORD_REQUIRED, PROTECTION_FAILED, FAILED,
}

data class BackupResult(val local: BackupStatus, val cloud: BackupStatus)

internal fun BackupStatus.canUploadBackgrounds(encrypt: Boolean): Boolean =
    !encrypt && (this == BackupStatus.SAVED || this == BackupStatus.UNCHANGED)

internal class BackupProtectionException : Exception()

/** 不把底层异常携带的配置、密码传给日志或界面。 */
internal fun protectBackupField(encrypt: () -> String): String = try {
    encrypt().also { check(it.isNotBlank()) }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    throw BackupProtectionException()
}

internal fun cloudBlocker(online: Boolean, authorized: Boolean, encrypt: Boolean, password: String?) = when {
    encrypt && password.isNullOrBlank() -> BackupStatus.PASSWORD_REQUIRED
    !online -> BackupStatus.OFFLINE
    !authorized -> BackupStatus.UNAUTHORIZED
    else -> null
}

internal fun BackupManifest.matchesCloud(other: BackupManifest?): Boolean =
    other != null && encrypted == other.encrypted && protectionId == other.protectionId &&
        deviceName == other.deviceName && contentSignature() == other.contentSignature()

/** 同一选择只打包一次。各目标独立报告，取消必须穿透，清理仍在工作区锁内。 */
internal suspend fun runBackupTargets(
    local: Boolean,
    cloud: Boolean,
    sameSelection: Boolean,
    prepare: suspend (BackupSelectorConfig.Scope) -> Unit,
    localCopy: suspend () -> Unit,
    cloudCopy: suspend () -> BackupStatus,
    cleanup: () -> Unit,
): BackupResult {
    var localStatus = BackupStatus.SKIPPED
    var cloudStatus = BackupStatus.SKIPPED
    suspend fun attempt(action: suspend () -> BackupStatus): BackupStatus = try {
        currentCoroutineContext().ensureActive()
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (_: WebDavUnauthorizedException) {
        BackupStatus.UNAUTHORIZED
    } catch (_: BackupProtectionException) {
        BackupStatus.PROTECTION_FAILED
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        BackupStatus.FAILED
    }

    suspend fun batch(save: Boolean, upload: Boolean) {
        try {
            val prepared = attempt {
                prepare(if (save) BackupSelectorConfig.Scope.Local else BackupSelectorConfig.Scope.WebDav)
                BackupStatus.SAVED
            }
            if (save) {
                localStatus = if (prepared.success) attempt {
                    localCopy()
                    BackupStatus.SAVED
                } else prepared
            }
            if (upload) cloudStatus = if (prepared.success) attempt(cloudCopy) else prepared
        } finally {
            cleanup()
        }
    }
    if (local && cloud && sameSelection) {
        batch(true, true)
    } else {
        if (local) batch(true, false)
        if (cloud) batch(false, true)
    }
    return BackupResult(localStatus, cloudStatus)
}
