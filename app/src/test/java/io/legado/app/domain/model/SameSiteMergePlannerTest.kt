package io.legado.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 同站点合并判定的单测。
 * 重点覆盖“谁当保留版本”：合并会删源，判错的代价是新版被旧版替代或书籍丢源。
 */
class SameSiteMergePlannerTest {

    private fun version(url: String, time: Long) = SourceVersion(url, url, time)

    @Test
    fun `newest import merges older local versions of the same site`() {
        val imported = listOf(version("https://a.com", 300))
        val local = listOf(
            version("https://www.a.com/", 100),
            version("http://a.com:8080/x", 200),
            version("https://b.com", 400),
        )

        val judgement = SameSiteMergePlanner.judge(imported, local)[0]!!

        assertEquals(SameSiteDecision.MERGE, judgement.decision)
        assertEquals(
            listOf("https://www.a.com/", "http://a.com:8080/x"),
            judgement.localVersions.map { it.sourceUrl },
        )
    }

    @Test
    fun `no judgement without local versions of the same site`() {
        val imported = listOf(version("https://a.com", 300), version("本地书源", 300))
        val local = listOf(version("https://b.com", 100))

        assertEquals(
            listOf<SameSiteJudgement?>(null, null),
            SameSiteMergePlanner.judge(imported, local),
        )
    }

    @Test
    fun `exact same url alone is an update not a merge`() {
        val imported = listOf(version("https://a.com", 300))
        val local = listOf(version("https://a.com", 100))

        assertNull(SameSiteMergePlanner.judge(imported, local)[0])
    }

    @Test
    fun `exact match plus other old versions only merges the others`() {
        val imported = listOf(version("https://a.com", 300))
        val local = listOf(version("https://a.com", 100), version("https://www.a.com", 200))

        val judgement = SameSiteMergePlanner.judge(imported, local)[0]!!

        assertEquals(SameSiteDecision.MERGE, judgement.decision)
        assertEquals(listOf("https://www.a.com"), judgement.localVersions.map { it.sourceUrl })
    }

    @Test
    fun `keeps local when it is not older than the import`() {
        val imported = listOf(version("https://a.com", 300))

        fun decision(localTime: Long): SameSiteDecision {
            val local = listOf(version("https://www.a.com", localTime))
            return SameSiteMergePlanner.judge(imported, local)[0]!!.decision
        }

        assertEquals(SameSiteDecision.KEEP_LOCAL, decision(400))
        assertEquals(SameSiteDecision.KEEP_LOCAL, decision(300))
    }

    @Test
    fun `older import sibling is superseded by the newest one`() {
        val imported = listOf(version("https://a.com", 300), version("https://www.a.com", 100))
        val local = listOf(version("http://a.com:8080", 50))

        val result = SameSiteMergePlanner.judge(imported, local)

        assertEquals(SameSiteDecision.MERGE, result[0]!!.decision)
        assertEquals(listOf("http://a.com:8080"), result[0]!!.localVersions.map { it.sourceUrl })
        assertEquals(SameSiteDecision.OLDER_IMPORT, result[1]!!.decision)
    }

    @Test
    fun `missing update time leaves the decision to the user`() {
        fun decision(imported: List<SourceVersion>, local: List<SourceVersion>) =
            SameSiteMergePlanner.judge(imported, local).map { it?.decision }

        val undecided = listOf(SameSiteDecision.UNDECIDED)

        assertEquals(
            undecided,
            decision(listOf(version("https://a.com", 0)), listOf(version("https://www.a.com", 100))),
        )
        assertEquals(
            undecided,
            decision(listOf(version("https://a.com", 300)), listOf(version("https://www.a.com", 0))),
        )
        assertEquals(
            listOf(SameSiteDecision.UNDECIDED, SameSiteDecision.UNDECIDED),
            decision(
                listOf(version("https://a.com", 300), version("https://www.a.com", 0)),
                listOf(version("http://a.com:8080", 50)),
            ),
        )
    }

    @Test
    fun `tie between imports has no single survivor`() {
        val imported = listOf(version("https://a.com", 300), version("https://www.a.com", 300))
        val local = listOf(version("http://a.com:8080", 50))

        val result = SameSiteMergePlanner.judge(imported, local)

        assertEquals(SameSiteDecision.UNDECIDED, result[0]!!.decision)
        assertEquals(SameSiteDecision.UNDECIDED, result[1]!!.decision)
    }

    @Test
    fun `ip address matches by ip and port`() {
        val imported = listOf(version("http://1.2.3.4:8080", 300))

        val samePort = SameSiteMergePlanner.judge(
            imported,
            listOf(version("http://1.2.3.4:8080/x", 100)),
        )
        val otherPort = SameSiteMergePlanner.judge(
            imported,
            listOf(version("http://1.2.3.4:9090", 100)),
        )

        assertEquals(SameSiteDecision.MERGE, samePort[0]!!.decision)
        assertNull(otherPort[0])
    }

    @Test
    fun `merge away lists only local versions that still share the imported site`() {
        val judgement = SameSiteMergePlanner.judge(
            listOf(version("https://a.com", 300)),
            listOf(
                version("https://a.com", 100),
                version("https://www.a.com", 200),
                version("http://a.com:8080/x", 150),
            ),
        )[0]!!
        assertEquals(SameSiteDecision.MERGE, judgement.decision)

        assertEquals(
            listOf("https://www.a.com", "http://a.com:8080/x"),
            SameSiteMergePlanner.mergeAwayUrls(judgement, "https://a.com"),
        )
        // 判断之后这条导入书源在 JSON 编辑里换了地址写法：仍是同站点，照常并入其他旧版
        assertEquals(
            listOf("https://www.a.com", "http://a.com:8080/x"),
            SameSiteMergePlanner.mergeAwayUrls(judgement, "https://www.a.com/"),
        )
        // 判断之后这条导入书源被改成了本地另一个旧版的地址：与导入地址相同的那条按“更新”处理，不再并入
        assertEquals(
            listOf("https://www.a.com"),
            SameSiteMergePlanner.mergeAwayUrls(judgement, "http://a.com:8080/x"),
        )
    }

    @Test
    fun `merge away drops a judgement made for another site`() {
        val judgement = SameSiteMergePlanner.judge(
            listOf(version("https://a.com", 300)),
            listOf(version("https://www.a.com", 200)),
        )[0]!!

        // 判断之后这条导入书源被改成了别的站点，原判断不能再拿来并掉本地旧版
        assertEquals(emptyList<String>(), SameSiteMergePlanner.mergeAwayUrls(judgement, "https://b.com"))
        assertEquals(emptyList<String>(), SameSiteMergePlanner.mergeAwayUrls(judgement, "本地书源"))
    }

    @Test
    fun `nothing is merged away without a merge decision`() {
        val keepLocal = SameSiteMergePlanner.judge(
            listOf(version("https://a.com", 100)),
            listOf(version("https://www.a.com", 200)),
        )[0]!!
        val undecided = SameSiteMergePlanner.judge(
            listOf(version("https://a.com", 0)),
            listOf(version("https://www.a.com", 200)),
        )[0]!!

        assertEquals(emptyList<String>(), SameSiteMergePlanner.mergeAwayUrls(keepLocal, "https://a.com"))
        assertEquals(emptyList<String>(), SameSiteMergePlanner.mergeAwayUrls(undecided, "https://a.com"))
        assertEquals(emptyList<String>(), SameSiteMergePlanner.mergeAwayUrls(null, "https://a.com"))
    }
}
