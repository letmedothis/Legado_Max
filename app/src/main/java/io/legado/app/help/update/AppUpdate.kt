package io.legado.app.help.update

import io.legado.app.help.coroutine.Coroutine
import kotlinx.coroutines.CoroutineScope

object AppUpdate {

    val gitHubUpdate: AppUpdateInterface by lazy {
        AppUpdateGitHub
    }
    val giteeUpdate: AppUpdateInterface by lazy {
        AppUpdateGitee
    }


    data class UpdateInfo(
        val tagName: String,
        val updateLog: String,
        val downloadUrl: String,
        val fileName: String
    )

    interface AppUpdateInterface {

        /**
         * 检查更新。返回 null 表示已是最新版本，不计为错误。
         */
        fun check(scope: CoroutineScope): Coroutine<UpdateInfo?>

        fun getAllVariants(scope: CoroutineScope): Coroutine<List<UpdateInfo>>

    }

}
