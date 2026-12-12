package io.legado.app.domain.model

/** 两个书源版本按最后更新时间比较的结果（以“待保存/待导入的一方”为基准） */
enum class SourceVersionRelation {
    /** 待保存/待导入的版本更新 */
    NEWER,

    /** 待保存/待导入的版本更旧 */
    OLDER,

    /** 更新时间相同 */
    SAME,

    /** 任一方没有更新时间（为 0），无法判断 */
    UNKNOWN,
}

object SourceVersionRule {

    /**
     * 比较两个版本的更新时间。
     *
     * 更新时间为 0 表示该书源从未记录过更新时间，此时不做猜测，一律返回 [SourceVersionRelation.UNKNOWN]，
     * 由调用方保持让用户确认，避免拿不到依据时误判成“更新”而直接覆盖。
     */
    fun relation(incoming: Long, existing: Long): SourceVersionRelation = when {
        incoming <= 0 || existing <= 0 -> SourceVersionRelation.UNKNOWN
        incoming > existing -> SourceVersionRelation.NEWER
        incoming < existing -> SourceVersionRelation.OLDER
        else -> SourceVersionRelation.SAME
    }
}
