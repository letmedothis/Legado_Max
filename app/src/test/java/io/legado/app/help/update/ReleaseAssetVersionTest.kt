package io.legado.app.help.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseAssetVersionTest {
    @Test
    fun releaseVersionSortsAfterOldFormatAndEarlierRunInSameMinute() {
        val release = releaseAsset("legado_3.26.12031200.38_release_universal.apk")

        assertEquals("3.26.12031200.38", release.versionName)
        assertTrue(release.isNewerThan("3.26.120312"))
        assertTrue(release.isNewerThan("3.26.12031200.37"))
        assertFalse(release.isNewerThan("3.26.12031200.38"))
        assertFalse(release.isNewerThan("3.26.12031200.39"))
    }

    @Test
    fun githubReleaseOmitsDebugApksFromAppUpdates() {
        val prefix = "legado_3.26.12031200.38"
        val release = GithubRelease(
            assets = listOf(
                asset("${prefix}_release_universal.apk").copy(contentType = "application/octet-stream"),
                asset("${prefix}_releaseS_universal.apk"),
                asset("${prefix}_legacy_universal.apk"),
                asset("${prefix}_debug_universal.apk"),
                asset("mapping.txt").copy(contentType = "application/octet-stream"),
            ),
            body = "",
            isPreRelease = true,
        )

        assertEquals(
            listOf(AppVariant.BETA_RELEASE, AppVariant.BETA_COEXIST, AppVariant.BETA_LEGACY),
            release.gitReleaseToAppReleaseInfo().map { it.appVariant }
        )
    }

    private fun releaseAsset(name: String) = asset(name).assetToAppReleaseInfo(true, "")

    private fun asset(name: String) = Asset(
        apkUrl = "",
        contentType = "application/vnd.android.package-archive",
        createdAt = "2026-12-03T04:00:00Z",
        downloadCount = 0,
        id = 1,
        name = name,
        state = "uploaded",
        url = "",
    )
}
