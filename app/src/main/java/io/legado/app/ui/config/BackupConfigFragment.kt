package io.legado.app.ui.config

import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.text.InputType
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.MenuProvider
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.preference.EditTextPreference
import androidx.preference.ListPreference
import androidx.preference.Preference
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.storage.Backup
import io.legado.app.help.storage.BackupResult
import io.legado.app.help.storage.BackupStatus
import io.legado.app.help.storage.BackupConfig
import io.legado.app.help.storage.BackupSelectorConfig
import io.legado.app.help.storage.BookCacheSelectorConfig
import io.legado.app.help.storage.ImportOldData
import io.legado.app.help.storage.Restore
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.lib.prefs.fragment.PreferenceFragment
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.help.storage.RestorePolicy
import io.legado.app.ui.config.backup.RestoreFileSelectorDialogFragment
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.dialog.BackupInfoDialog
import io.legado.app.ui.widget.dialog.BackupSelectorDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.FileDoc
import io.legado.app.utils.applyTint
import io.legado.app.utils.applyTopBarTint
import io.legado.app.utils.checkWrite
import io.legado.app.utils.getPrefString
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.launch
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.toEditable
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx


class BackupConfigFragment : PreferenceFragment(),
    SharedPreferences.OnSharedPreferenceChangeListener,
    MenuProvider {

    private val viewModel by activityViewModels<ConfigViewModel>()
    private val waitDialog by lazy { WaitDialog(requireContext()) }
    private var backupJob: Job? = null
    private var restoreJob: Job? = null
    private var backupLocalOnly = false

    private fun updateWaitDialog(prefix: String, itemName: String) {
        listView.post {
            waitDialog.setText("$prefix：$itemName")
        }
    }

    private val selectBackupPath = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            if (uri.isContentScheme()) {
                AppConfig.backupPath = uri.toString()
            } else {
                AppConfig.backupPath = uri.path
            }
        }
    }
    private val backupDir = registerForActivityResult(HandleFileContract()) { result ->
        result.uri?.let { uri ->
            if (uri.isContentScheme()) {
                AppConfig.backupPath = uri.toString()
                backup(uri.toString())
            } else {
                uri.path?.let { path ->
                    AppConfig.backupPath = path
                    backup(path)
                }
            }
        }
    }
    private val restoreDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            if (AppConfig.restoreShowSelector) {
                showRestoreFileSelector(uri)
            } else {
                waitDialog.setText(getString(R.string.fvd_restoring))
                waitDialog.show()
                val task = Coroutine.async {
                    Restore.restore(appCtx, uri, currentRestorePolicy()) { itemName ->
                        updateWaitDialog(getString(R.string.restore), itemName)
                    }
                }.onFinally {
                    waitDialog.dismiss()
                }
                waitDialog.setOnCancelListener {
                    task.cancel()
                }
            }
        }
    }
    private val restoreOld = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ImportOldData.importUri(appCtx, uri)
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.pref_config_backup)
        findPreference<EditTextPreference>(PreferKey.webDavPassword)?.let {
            it.setOnBindEditTextListener { editText ->
                editText.inputType =
                    InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_CLASS_TEXT
                editText.setSelection(editText.text.length)
            }
        }
        findPreference<Preference>(PreferKey.backupEncrypt)?.setOnPreferenceChangeListener { _, value ->
            val allowed = value != true || !LocalConfig.password.isNullOrBlank()
            if (!allowed) appCtx.toastOnUi(R.string.backup_need_password)
            allowed
        }
        findPreference<EditTextPreference>(PreferKey.backupPassword)?.let { pref ->
            // 值存在 LocalConfig（隔离在 local_plus），不进默认 prefs、也不进 config.xml 备份
            pref.summary = backupPasswordSummary(LocalConfig.password)
            pref.setOnBindEditTextListener { editText ->
                editText.inputType =
                    InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_CLASS_TEXT
                editText.setText(LocalConfig.password ?: "")
            }
            pref.setOnPreferenceChangeListener { preference, value ->
                val password = value?.toString()?.takeIf { it.isNotBlank() }
                if (password == null && AppConfig.backupEncrypt) {
                    appCtx.toastOnUi(R.string.backup_need_password)
                    return@setOnPreferenceChangeListener false
                }
                LocalConfig.password = password
                (preference as EditTextPreference).summary = backupPasswordSummary(password)
                false
            }
        }
        findPreference<EditTextPreference>(PreferKey.webDavDir)?.let {
            it.setOnBindEditTextListener { editText ->
                editText.text = AppConfig.webDavDir?.toEditable()
                editText.setSelection(editText.text.length)
            }
        }
        findPreference<EditTextPreference>(PreferKey.webDavDeviceName)?.let {
            it.setOnBindEditTextListener { editText ->
                editText.text = AppConfig.webDavDeviceName?.toEditable()
                editText.setSelection(editText.text.length)
            }
        }
        upPreferenceSummary(PreferKey.webDavUrl, getPrefString(PreferKey.webDavUrl))
        upPreferenceSummary(PreferKey.webDavAccount, getPrefString(PreferKey.webDavAccount))
        upPreferenceSummary(PreferKey.webDavPassword, getPrefString(PreferKey.webDavPassword))
        upPreferenceSummary(PreferKey.webDavDir, AppConfig.webDavDir)
        upPreferenceSummary(PreferKey.webDavDeviceName, AppConfig.webDavDeviceName)
        upPreferenceSummary(PreferKey.backupPath, getPrefString(PreferKey.backupPath))
        findPreference<io.legado.app.lib.prefs.Preference>("web_dav_backup")
            ?.onLongClick {
                appCtx.toastOnUi(R.string.backup_local_only)
                backup(true)
                true
            }
        findPreference<io.legado.app.lib.prefs.Preference>("web_dav_restore")
            ?.onLongClick {
                restoreFromLocal()
                true
            }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        activity?.setTitle(R.string.backup_restore)
        preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
        listView.setEdgeEffectColor(primaryColor)
        activity?.addMenuProvider(this, viewLifecycleOwner)
        if (!LocalConfig.backupHelpVersionIsLast) {
            showHelp("webDavHelp")
        }
    }

    override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
        menuInflater.inflate(R.menu.backup_restore, menu)
        menu.applyTopBarTint(requireContext())
    }

    override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
        when (menuItem.itemId) {
            R.id.menu_help -> {
                showHelp("webDavHelp")
                return true
            }

            R.id.menu_log -> showDialogFragment<AppLogDialog>()
        }
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        when (key) {
            PreferKey.backupPath -> upPreferenceSummary(key, getPrefString(key))
            PreferKey.webDavUrl,
            PreferKey.webDavAccount,
            PreferKey.webDavPassword,
            PreferKey.webDavDir -> listView.post {
                upPreferenceSummary(key, appCtx.getPrefString(key))
                viewModel.upWebDavConfig()
            }

            PreferKey.webDavDeviceName -> upPreferenceSummary(key, getPrefString(key))
        }
    }

    private fun backupPasswordSummary(password: String?): String =
        if (password.isNullOrBlank()) {
            getString(R.string.backup_password_unset)
        } else {
            "*".repeat(password.length.coerceIn(1, 12))
        }

    private fun upPreferenceSummary(preferenceKey: String, value: String?) {
        val preference = findPreference<Preference>(preferenceKey) ?: return
        when (preferenceKey) {
            PreferKey.webDavUrl ->
                if (value.isNullOrBlank()) {
                    preference.summary = getString(R.string.web_dav_url_s)
                } else {
                    preference.summary = value
                }

            PreferKey.webDavAccount ->
                if (value.isNullOrBlank()) {
                    preference.summary = getString(R.string.web_dav_account_s)
                } else {
                    preference.summary = value
                }

            PreferKey.webDavPassword ->
                if (value.isNullOrEmpty()) {
                    preference.summary = getString(R.string.web_dav_pw_s)
                } else {
                    preference.summary = "*".repeat(value.length)
                }

            PreferKey.webDavDir -> preference.summary = when (value) {
                null -> "legado"
                else -> value
            }

            else -> {
                if (preference is ListPreference) {
                    val index = preference.findIndexOfValue(value)
                    // Set the summary to reflect the new value.
                    preference.summary = if (index >= 0) preference.entries[index] else null
                } else {
                    preference.summary = value
                }
            }
        }
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        when (preference.key) {
            PreferKey.backupPath -> selectBackupPath.launch()
            PreferKey.restoreIgnore -> backupIgnore()
            "backup_selector" -> showBackupSelector()
            "book_cache_selector" -> showBookCacheSelector()
            "web_dav_backup" -> backup()
            "web_dav_restore" -> restore()
            "import_old" -> restoreOld.launch()
            "viewBackupInfo" -> showBackupInfo()
            "viewRestoreInfo" -> showRestoreInfo()
        }
        return super.onPreferenceTreeClick(preference)
    }

    /**
     * 备份忽略设置
     */
    private fun backupIgnore() {
        val checkedItems = BooleanArray(BackupConfig.ignoreKeys.size) {
            BackupConfig.ignoreConfig[BackupConfig.ignoreKeys[it]] ?: false
        }
        alert(R.string.restore_ignore) {
            multiChoiceItems(BackupConfig.ignoreTitle, checkedItems) { _, which, isChecked ->
                BackupConfig.ignoreConfig[BackupConfig.ignoreKeys[which]] = isChecked
            }
            onDismiss {
                BackupConfig.saveIgnoreConfig()
            }
        }
    }

    /**
     * 显示备份选择器 - Compose版本
     *
     * 选择器内按「本地备份 / WebDAV 云备份」两个选项卡分别选择各自的备份内容，
     * 备份目标（本地备份路径、WebDAV 设置）仍由本页上方的设置项统一配置。
     */
    private fun showBackupSelector() {
        showDialogFragment(BackupSelectorDialog())
    }

    /**
     * 显示书籍缓存选择器
     */
    private fun showBookCacheSelector() {
        if (!BookCacheSelectorConfig.hasBooksWithCache()) {
            appCtx.toastOnUi(R.string.no_book_cache)
            return
        }
        io.legado.app.ui.book.cacheSelector.BookCacheSelectorActivity.start(requireContext())
    }

    /**
     * 显示备份信息
     */
    private fun showBackupInfo() {
        BackupInfoDialog.newInstance(BackupInfoDialog.Mode.Backup)
            .show(childFragmentManager, "backupInfo")
    }

    /**
     * 显示恢复信息
     */
    private fun showRestoreInfo() {
        BackupInfoDialog.newInstance(BackupInfoDialog.Mode.Restore)
            .show(childFragmentManager, "restoreInfo")
    }

    fun backup(localOnly: Boolean = false) {
        backupLocalOnly = localOnly
        val backupPath = AppConfig.backupPath
        if (backupPath.isNullOrEmpty()) {
            backupDir.launch()
        } else {
            if (backupPath.isContentScheme()) {
                lifecycleScope.launch {
                    val canWrite = withContext(IO) {
                        FileDoc.fromDir(backupPath).checkWrite()
                    }
                    if (canWrite) {
                        backup(backupPath)
                    } else {
                        backupDir.launch()
                    }
                }
            } else {
                backupUsePermission(backupPath)
            }
        }
    }

    private fun backup(backupPath: String, cloudOnly: Boolean = false) {
        val context = requireContext()
        val prefix = getString(R.string.backup)
        val localOnly = backupLocalOnly && !cloudOnly
        backupJob?.cancel()
        waitDialog.setText(prefix)
        waitDialog.setOnCancelListener { backupJob?.cancel() }
        waitDialog.show()
        backupJob = viewLifecycleOwner.lifecycleScope.launch {
            val owner = currentCoroutineContext()[Job]
            try {
                val result = Backup.backupLocked(context, backupPath, localOnly, cloudOnly) { item ->
                    activity?.runOnUiThread {
                        if (owner?.isActive == true) waitDialog.setText("$prefix：$item")
                    }
                }
                showBackupResult(result, backupPath)
            } catch (e: Exception) {
                ensureActive()
                AppLog.put("备份失败 ${e.javaClass.simpleName}")
                appCtx.toastOnUi(R.string.backup_target_failed)
            } finally {
                if (backupJob === owner) waitDialog.dismiss()
            }
        }
    }

    private fun showBackupResult(result: BackupResult, path: String) {
        fun label(status: BackupStatus, cloud: Boolean) = getString(
            when (status) {
                BackupStatus.SAVED -> if (cloud) R.string.backup_plain else R.string.backup_success
                BackupStatus.ENCRYPTED -> R.string.backup_encrypted
                BackupStatus.UNCHANGED -> R.string.backup_same
                BackupStatus.UNCHANGED_ENCRYPTED -> R.string.backup_same_encrypted
                BackupStatus.OFFLINE -> R.string.backup_offline
                BackupStatus.UNAUTHORIZED -> R.string.webdav_application_authorization_error
                BackupStatus.PASSWORD_REQUIRED -> R.string.backup_need_password
                BackupStatus.PROTECTION_FAILED -> R.string.backup_protection_failed
                BackupStatus.FAILED -> R.string.backup_target_failed
                BackupStatus.SKIPPED -> R.string.backup_not_requested
            }
        )
        val summary = getString(
            R.string.backup_outcome, label(result.local, false), label(result.cloud, true)
        )
        val retryCloud = !result.cloud.success && result.cloud != BackupStatus.SKIPPED
        if (retryCloud || result.local == BackupStatus.FAILED || result.local == BackupStatus.PROTECTION_FAILED) {
            alert(R.string.backup) {
                setMessage(summary)
                if (retryCloud) {
                    positiveButton(R.string.backup_retry_cloud) { backup(path, cloudOnly = true) }
                    negativeButton(R.string.cancel)
                } else {
                    positiveButton(android.R.string.ok)
                }
            }
        } else {
            appCtx.toastOnUi(summary)
        }
    }

    private fun backupUsePermission(path: String) {
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted {
                backup(path)
            }
            .request()
    }

    fun restore() {
        waitDialog.setText(R.string.loading)
        waitDialog.setOnCancelListener {
            restoreJob?.cancel()
        }
        waitDialog.show()
        Coroutine.async {
            restoreJob = coroutineContext[Job]
            showRestoreDialog(requireContext())
        }.onError {
            AppLog.put("恢复备份出错WebDavError\n${it.localizedMessage}", it)
            if (context == null) {
                return@onError
            }
            alert {
                setTitle(R.string.restore)
                setMessage(getString(R.string.fvd_webdav_error, it.localizedMessage))
                okButton {
                    restoreFromLocal()
                }
                cancelButton()
            }
        }.onFinally {
            waitDialog.dismiss()
        }
    }

    private suspend fun showRestoreDialog(context: Context) {
        val names = withContext(IO) { AppWebDav.getBackupNames() }
        if (AppWebDav.isJianGuoYun && names.size > 700) {
            context.toastOnUi(getString(R.string.fvd_jianguoyun_limit))
        }
        if (names.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            withContext(Main) {
                context.selector(
                    title = context.getString(R.string.select_restore_file),
                    items = names
                ) { _, index ->
                    if (index in 0 until names.size) {
                        listView.post {
                            restoreWebDav(names[index])
                        }
                    }
                }
            }
        } else {
            throw NoStackTraceException("Web dav no back up file")
        }
    }

    private fun restoreWebDav(name: String) {
        waitDialog.setText(getString(R.string.fvd_downloading))
        waitDialog.show()
        val task = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val staging = AppWebDav.downloadAndUnzipBackup(name)
                if (AppConfig.restoreShowSelector) {
                    showRestoreSelectorFromPath(staging, currentRestorePolicy())
                    return@launch
                }
                try {
                    waitDialog.setText(getString(R.string.fvd_restoring))
                    Restore.restoreLocked(staging, currentRestorePolicy()) { itemName ->
                        updateWaitDialog(getString(R.string.restore), itemName)
                    }
                } finally {
                    Restore.discardStaging(staging)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.put("WebDav恢复出错\n${e.localizedMessage}", e)
                appCtx.toastOnUi(getString(R.string.fvd_webdav_restore_error, e.localizedMessage))
            } finally {
                waitDialog.dismiss()
            }
        }
        waitDialog.setOnCancelListener {
            task.cancel()
        }
    }

    private fun restoreFromLocal() {
        restoreDoc.launch {
            title = getString(R.string.select_restore_file)
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("zip")
        }
    }

    private fun currentRestorePolicy(): RestorePolicy =
        RestorePolicy.fromKey(AppConfig.restorePolicyKey)

    /**
     * 显示恢复文件选择对话框
     * 解压ZIP并列出文件供用户选择
     */
    private fun showRestoreFileSelector(uri: android.net.Uri) {
        waitDialog.setText(getString(R.string.fvd_reading_backup))
        waitDialog.show()

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val tempPath = Restore.stageLocalArchive(requireContext(), uri)
                showRestoreSelectorFromPath(tempPath, currentRestorePolicy())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                waitDialog.dismiss()
                AppLog.put("读取备份文件出错\n${e.localizedMessage}", e)
                appCtx.toastOnUi(getString(R.string.fvd_read_backup_error, e.localizedMessage))
            }
        }
    }

    /**
     * 从已解压的目录显示恢复文件选择器
     */
    private suspend fun showRestoreSelectorFromPath(
        tempPath: String,
        policy: RestorePolicy = currentRestorePolicy(),
    ) {
        // 选择器自身有独立的进度弹窗，这里必须收起等待框，
        // 否则用户取消选择器后「读取备份文件…」会一直留在屏幕上
        waitDialog.dismiss()
        try {
            showDialogFragment(RestoreFileSelectorDialogFragment.newInstance(tempPath, policy))
        } catch (e: Exception) {
            Restore.discardStaging(tempPath)
            throw e
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        waitDialog.dismiss()
    }

}
