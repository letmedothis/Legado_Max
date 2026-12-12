package io.legado.app.ui.association

import android.annotation.SuppressLint
import android.content.Context
import android.content.DialogInterface
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.Toolbar
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.DialogCustomGroupBinding
import io.legado.app.databinding.DialogRecyclerViewBinding
import io.legado.app.databinding.ItemSourceImportBinding
import io.legado.app.domain.model.SourceVersion
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.book.source.edit.BookSourceEditLauncher
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.dpToPx
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.gone
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.setLayout
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.utils.visible
import kotlinx.coroutines.launch
import splitties.views.onClick

/**
 * 导入书源弹出窗口
 */
class ImportBookSourceDialog() : BaseDialogFragment(R.layout.dialog_recycler_view),
    Toolbar.OnMenuItemClickListener,
    CodeDialog.Callback {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val binding by viewBinding(DialogRecyclerViewBinding::bind)
    private val viewModel by viewModels<ImportBookSourceViewModel>()
    private val adapter by lazy { SourcesAdapter(requireContext()) }
    private var enableLocate = false
    // 打开本地旧版编辑页后置位，返回弹窗时重新比对
    private var refreshComparisonOnResume = false
    private val canShowLocate: Boolean
        get() = arguments?.getBoolean("finishOnDismiss") != true

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onResume() {
        super.onResume()
        // 从本地旧版编辑页返回：期间本地书源可能被改动或删除，重新比对再让用户决定
        if (refreshComparisonOnResume) {
            refreshComparisonOnResume = false
            viewModel.comparisonSource()
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        if (arguments?.getBoolean("finishOnDismiss") == true) {
            activity?.finish()
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.toolBar.setBackgroundColor(primaryColor)
        binding.toolBar.setTitle(R.string.import_book_source)
        binding.rotateLoading.visible()
        initMenu()
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        binding.tvCancel.visible()
        binding.tvCancel.setOnClickListener {
            dismissAllowingStateLoss()
        }
        binding.tvOk.visible()
        binding.tvOk.setOnClickListener {
            confirmImport()
        }
        binding.tvFooterLeft.visible()
        binding.tvFooterLeft.setOnClickListener {
            val selectAll = viewModel.isSelectAll
            viewModel.selectStatus.forEachIndexed { index, b ->
                if (b != !selectAll) {
                    viewModel.selectStatus[index] = !selectAll
                }
            }
            adapter.notifyDataSetChanged()
            upSelectText()
        }
        viewModel.errorLiveData.observe(this) {
            binding.rotateLoading.gone()
            binding.tvMsg.apply {
                text = it
                visible()
            }
        }
        viewModel.successLiveData.observe(this) {
            binding.rotateLoading.gone()
            if (it > 0) {
                adapter.setItems(viewModel.allSources)
                upSelectText()
            } else {
                binding.tvMsg.apply {
                    setText(R.string.wrong_format)
                    visible()
                }
            }
            // 同站点判断是随比对结果一起刷新的，这里顺带提示可合并的条数
            viewModel.takeSiteJudgeResult()?.let { mergeCount ->
                toastOnUi(getString(R.string.same_site_judged, mergeCount))
            }
        }
        val source = arguments?.getString("source")
        if (source.isNullOrEmpty()) {
            dismiss()
            return
        }
        viewModel.importSource(source)
    }

    /**
     * 确定导入。勾选项里有“同站点合并”时先确认一次：合并会把本地旧版送进回收站，
     * 不适合和普通导入一样点一下就执行。
     */
    private fun confirmImport() {
        val mergeCount = viewModel.pendingMergeCount()
        if (mergeCount > 0) {
            alert(R.string.import_merge_title) {
                setMessage(
                    getString(R.string.import_merge_confirm_msg, mergeCount) +
                        // 回收站停用时被合并的旧版是直接删除，文案里“进入回收站”不成立，补不可恢复提醒
                        if (AppConfig.sourceRecycleBinEnabled) "" else
                            "\n\n" + getString(R.string.overwrite_irrecoverable_hint)
                )
                okButton { importSelected() }
                cancelButton()
            }
            return
        }
        importSelected()
    }

    private fun importSelected() {
        val waitDialog = WaitDialog(requireContext())
        waitDialog.show()
        viewModel.importSelect {
            waitDialog.dismiss()
            dismissAllowingStateLoss()
        }
    }

    /**
     * 打开本地旧版书源的编辑页比较，返回弹窗后会重新比对。
     * 同站点有多个本地版本时先让用户选一个。
     */
    private fun openLocalVersions(versions: List<SourceVersion>) {
        if (versions.size > 1) {
            val names: List<CharSequence> = versions.map { "${it.sourceName} ${it.sourceUrl}" }
            alert(R.string.view_existing_source) {
                items(names) { _, index ->
                    openLocalVersions(listOf(versions[index]))
                }
            }
            return
        }
        val sourceUrl = versions.singleOrNull()?.sourceUrl ?: return
        refreshComparisonOnResume = true
        lifecycleScope.launch {
            BookSourceEditLauncher.open(requireContext(), sourceUrl)
        }
    }

    private fun upSelectText() {
        if (viewModel.isSelectAll) {
            binding.tvFooterLeft.text = getString(
                R.string.select_cancel_count,
                viewModel.selectCount,
                viewModel.allSources.size
            )
        } else {
            binding.tvFooterLeft.text = getString(
                R.string.select_all_count,
                viewModel.selectCount,
                viewModel.allSources.size
            )
        }
    }

    private fun initMenu() {
        binding.toolBar.setOnMenuItemClickListener(this)
        binding.toolBar.inflateMenu(R.menu.import_source)
        binding.toolBar.menu.apply {
            findItem(R.id.menu_keep_original_name)
                ?.isChecked = AppConfig.importKeepName
            findItem(R.id.menu_keep_group)
                ?.isChecked = AppConfig.importKeepGroup
            findItem(R.id.menu_keep_enable)
                ?.isChecked = AppConfig.importKeepEnable
            findItem(R.id.menu_show_comment)
                ?.isChecked = AppConfig.importShowComment
            findItem(R.id.menu_enable_locate)
                ?.apply {
                    isVisible = canShowLocate
                    isChecked = enableLocate
                }
        }
    }

    @SuppressLint("InflateParams", "NotifyDataSetChanged")
    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_new_group -> alertCustomGroup(item)
            R.id.menu_select_new_source -> {
                val selectAllNew = viewModel.isSelectAllNew
                viewModel.newSourceStatus.forEachIndexed { index, b ->
                    if (b) {
                        viewModel.selectStatus[index] = !selectAllNew
                    }
                }
                adapter.notifyDataSetChanged()
                upSelectText()
            }

            R.id.menu_select_update_source -> {
                val selectAllUpdate = viewModel.isSelectAllUpdate
                viewModel.updateSourceStatus.forEachIndexed { index, b ->
                    if (b) {
                        viewModel.selectStatus[index] = !selectAllUpdate
                    }
                }
                adapter.notifyDataSetChanged()
                upSelectText()
            }

            R.id.menu_import_merge_same_site -> viewModel.judgeSameSite()

            R.id.menu_keep_original_name -> {
                item.isChecked = !item.isChecked
                putPrefBoolean(PreferKey.importKeepName, item.isChecked)
            }

            R.id.menu_keep_group -> {
                item.isChecked = !item.isChecked
                putPrefBoolean(PreferKey.importKeepGroup, item.isChecked)
            }

            R.id.menu_keep_enable -> {
                item.isChecked = !item.isChecked
                AppConfig.importKeepEnable = item.isChecked
            }

            R.id.menu_show_comment -> {
                item.isChecked = !item.isChecked
                AppConfig.importShowComment = item.isChecked
                adapter.notifyDataSetChanged()
            }

            R.id.menu_enable_locate -> {
                item.isChecked = !item.isChecked
                enableLocate = item.isChecked
                adapter.notifyDataSetChanged()
            }
        }
        return false
    }

    private fun alertCustomGroup(item: MenuItem) {
        alert(R.string.diy_edit_source_group) {
            val alertBinding = DialogCustomGroupBinding.inflate(layoutInflater).apply {
                val groups = appDb.bookSourceDao.allGroups()
                textInputLayout.setHint(R.string.group_name)
                editView.setFilterValues(groups.toList())
                editView.dropDownHeight = 180.dpToPx()
            }
            customView {
                alertBinding.root
            }
            okButton {
                viewModel.isAddGroup = alertBinding.swAddGroup.isChecked
                viewModel.groupName = alertBinding.editView.text?.toString()
                if (viewModel.groupName.isNullOrBlank()) {
                    item.title = getString(R.string.diy_source_group)
                } else {
                    val group = getString(R.string.diy_edit_source_group_title, viewModel.groupName)
                    if (viewModel.isAddGroup) {
                        item.title = "+$group"
                    } else {
                        item.title = group
                    }
                }
            }
            cancelButton()
        }
    }

    override fun onCodeSave(code: String, requestId: String?) {
        requestId?.toInt()?.let {
            GSON.fromJsonObject<BookSource>(code).getOrNull()?.let { source ->
                viewModel.allSources[it] = source
                adapter.setItem(it, source)
                // 地址或更新时间可能被改了：状态提示、勾选和同站点判断都按改后的内容重新算
                viewModel.comparisonSource()
            }
        }
    }

    inner class SourcesAdapter(context: Context) :
        RecyclerAdapter<BookSource, ItemSourceImportBinding>(context) {

        override fun getViewBinding(parent: ViewGroup): ItemSourceImportBinding {
            return ItemSourceImportBinding.inflate(inflater, parent, false)
        }

        override fun convert(
            holder: ItemViewHolder,
            binding: ItemSourceImportBinding,
            item: BookSource,
            payloads: MutableList<Any>
        ) {
            binding.apply {
                cbSourceName.isChecked = viewModel.selectStatus[holder.layoutPosition]
                cbSourceName.text = item.bookSourceName
                if (AppConfig.importShowComment) {
                    item.bookSourceComment?.takeIf{ it.isNotBlank() }?.let {
                        showComment.text = it
                        showComment.visible()
                        showComment.setOnClickListener {
                            if (showComment.maxLines == 3) {
                                showComment.maxLines = 39
                            } else {
                                showComment.maxLines = 3
                            }
                        }
                    } ?: run {
                        showComment.gone()
                    }
                } else {
                    showComment.gone()
                }
                tvSourceState.setText(viewModel.importState(holder.layoutPosition).label)
                val localVersions = viewModel.localVersions(holder.layoutPosition)
                if (localVersions.isEmpty()) {
                    ivOpenExisting.gone()
                } else {
                    ivOpenExisting.visible()
                }
                val localSource = viewModel.checkSources[holder.layoutPosition]
                if (canShowLocate && enableLocate && localSource != null) {
                    ivLocate.visible()
                } else {
                    ivLocate.gone()
                }
            }
        }

        override fun registerListener(holder: ItemViewHolder, binding: ItemSourceImportBinding) {
            binding.apply {
                cbSourceName.setOnUserCheckedChangeListener { isChecked ->
                    viewModel.selectStatus[holder.layoutPosition] = isChecked
                    upSelectText()
                }
                root.onClick {
                    cbSourceName.isChecked = !cbSourceName.isChecked
                    viewModel.selectStatus[holder.layoutPosition] = cbSourceName.isChecked
                    upSelectText()
                }
                tvOpen.setOnClickListener {
                    val source = viewModel.allSources[holder.layoutPosition]
                    showDialogFragment(
                        CodeDialog(
                            GSON.toJson(source),
                            disableEdit = false,
                            requestId = holder.layoutPosition.toString()
                        )
                    )
                }
                ivOpenExisting.setOnClickListener {
                    openLocalVersions(viewModel.localVersions(holder.layoutPosition))
                }
                ivLocate.setOnClickListener {
                    val source = viewModel.checkSources.getOrNull(holder.layoutPosition)
                        ?: return@setOnClickListener
                    AppLog.put("点击定位图标: url=${source.bookSourceUrl}, name=${source.bookSourceName}")
                    startActivity<BookSourceActivity> {
                        putExtra("locateSourceUrl", source.bookSourceUrl)
                        putExtra("locateSourceName", source.bookSourceName)
                    }
                    dismissAllowingStateLoss()
                }
            }
        }

    }

}
