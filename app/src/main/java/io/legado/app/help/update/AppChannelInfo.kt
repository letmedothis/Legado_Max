package io.legado.app.help.update

import io.legado.app.constant.AppConst.appInfo

/**
 * 应用内版本/渠道信息的展示口径。
 *
 * 三种 flavor 的包名不同、更新渠道也不同（见 README「版本说明」），
 * 过去 About 页只显示 versionName，用户难以判断自己装的是哪个渠道、
 * 也不清楚该去哪里找更新。这里集中定义展示文案，便于单测。
 */
object AppChannelInfo {

    /** 当前安装的渠道标识，例如「测试版（共存包）」 */
    val channelLabel: String
        get() = channelLabelOf(appInfo.appVariant)

    /** 当前版本完整描述：版本名 + 渠道 + 构建号 */
    val displayVersion: String
        get() = "${appInfo.versionName} · $channelLabel (${appInfo.versionCode})"

    /** 是否为测试渠道（debug 构建由 AppConst 归为 BETA_RELEASE），用于更新日志弹窗的风险提示 */
    val isBeta: Boolean
        get() = appInfo.appVariant.isBeta()

    /** 测试渠道的更新日志弹窗附加提示；正式渠道返回空串 */
    val betaNotice: String
        get() = if (isBeta) BETA_NOTICE else ""

    fun channelLabelOf(variant: AppVariant): String = when (variant) {
        AppVariant.OFFICIAL -> "正式版"
        AppVariant.BETA_RELEASE -> "测试版"
        AppVariant.BETA_LEGACY -> "兼容版（可覆盖原版）"
        AppVariant.BETA_COEXIST -> "测试版（共存包）"
        AppVariant.UNKNOWN -> "调试/未知构建"
    }

    private const val BETA_NOTICE =
        "\n\n---\n> ⚠️ 当前为测试渠道，更新可能频繁且未经完整回归。\n" +
            "> 升级前请先备份书架与书源；如需稳定版本，请在 GitHub Releases 选择正式版安装包。"
}
