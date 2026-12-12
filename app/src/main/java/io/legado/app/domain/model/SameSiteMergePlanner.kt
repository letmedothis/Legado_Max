package io.legado.app.domain.model

/** 导入书源在同站点判断后的结论 */
enum class SameSiteDecision {
    /** 导入版本是同站点里最新的：导入后替代本地旧版 */
    MERGE,

    /** 本地版本不比导入版本旧：保留本地，不合并 */
    KEEP_LOCAL,

    /** 同一批导入里已有更新的同站点版本：这条是旧版 */
    OLDER_IMPORT,

    /** 有版本缺更新时间，或导入版本之间打平：判断不了，交给用户 */
    UNDECIDED,
}

/**
 * 同站点判断结果。
 *
 * [localVersions] 是本地与导入书源同站点、但地址不同的版本；
 * 地址相同的那条按“更新/已有”处理，不在这里。
 */
data class SameSiteJudgement(
    val decision: SameSiteDecision,
    val localVersions: List<SourceVersion>,
)

object SameSiteMergePlanner {

    /**
     * 对一批待导入的书源逐条做同站点判断。
     *
     * 同一站点（含本批导入里的同站点版本和本地版本）中，只有“严格最新”的导入版本才合并，
     * 避免两个版本争当保留版本、或导入的旧版本反过来替代本地的新版本。
     *
     * @param local 本地全部书源版本
     * @return 与 [imported] 等长；没有“地址不同的同站点本地版本”时为 null
     */
    fun judge(
        imported: List<SourceVersion>,
        local: List<SourceVersion>,
    ): List<SameSiteJudgement?> {
        val importedSites = imported.map { SourceSiteKey.of(it.sourceUrl) }
        val localBySite = local.groupBy { SourceSiteKey.of(it.sourceUrl) }
        val importedIndexesBySite = importedSites
            .withIndex()
            .filter { it.value != null }
            .groupBy({ it.value!! }, { it.index })
        return importedSites.mapIndexed { index, site ->
            if (site == null) return@mapIndexed null
            val me = imported[index]
            val locals = localBySite[site].orEmpty()
            // 只排除与导入版本地址相同的本地版本——它按“更新/已有”处理，不算合并
            val others = locals.filter { it.sourceUrl != me.sourceUrl }
            if (others.isEmpty()) return@mapIndexed null
            val siblings = importedIndexesBySite[site].orEmpty()
                .filter { it != index }
                .map { imported[it] }
            SameSiteJudgement(decide(me, siblings, locals), others)
        }
    }

    /**
     * 导入地址为 [importedUrl] 的书源时要并入的本地旧版本地址，空列表表示不合并。
     *
     * [judgement] 是按判断时的导入地址算的。判断之后这条导入书源可能被改过地址（例如编辑 JSON），
     * 这时结果已经过期，不能拿来并掉别的站点的本地版本：只保留与当前地址仍属同一站点的本地版本。
     */
    fun mergeAwayUrls(judgement: SameSiteJudgement?, importedUrl: String): List<String> {
        if (judgement?.decision != SameSiteDecision.MERGE) return emptyList()
        val siteKey = SourceSiteKey.of(importedUrl) ?: return emptyList()
        return judgement.localVersions.map { it.sourceUrl }
            .filter { it != importedUrl && SourceSiteKey.of(it.sourceUrl) == siteKey }
    }

    private fun decide(
        me: SourceVersion,
        siblings: List<SourceVersion>,
        locals: List<SourceVersion>,
    ): SameSiteDecision {
        val myTime = me.lastUpdateTime
        // 有任何一方没有更新时间就不猜：合并会删源，依据不全时交给用户
        if (myTime <= 0 || (siblings + locals).any { it.lastUpdateTime <= 0 }) {
            return SameSiteDecision.UNDECIDED
        }
        if ((siblings + locals).all { it.lastUpdateTime < myTime }) {
            return SameSiteDecision.MERGE
        }
        return when {
            siblings.any { it.lastUpdateTime > myTime } -> SameSiteDecision.OLDER_IMPORT
            locals.any { it.lastUpdateTime >= myTime } -> SameSiteDecision.KEEP_LOCAL
            // 只和导入批次里的同站点版本打平，留不出唯一的保留版本
            else -> SameSiteDecision.UNDECIDED
        }
    }
}
