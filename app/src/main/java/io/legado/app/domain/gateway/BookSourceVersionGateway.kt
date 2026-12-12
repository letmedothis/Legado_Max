package io.legado.app.domain.gateway

import io.legado.app.domain.model.SourceVersion

/** 书源版本查询：供保存/导入前判断新旧、识别同站点版本使用 */
interface BookSourceVersionGateway {

    /** 本地全部书源的版本信息（地址、名称、更新时间），不含规则内容 */
    suspend fun listVersions(): List<SourceVersion>
}
