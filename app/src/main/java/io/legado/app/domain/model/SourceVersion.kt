package io.legado.app.domain.model

/**
 * 书源的一个版本，只带判断新旧、识别同站点需要的字段。
 *
 * 书源以地址为主键，但同一站点的不同版本地址写法可能不同（http/https、是否 www、结尾斜杠），
 * 所以“是不是同一个书源”不能只看地址字符串是否相等。
 */
data class SourceVersion(
    val sourceUrl: String,
    val sourceName: String,
    val lastUpdateTime: Long,
)
