package io.legado.app.ui.widget.dialog

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.databinding.DialogRecyclerViewBinding
import io.legado.app.databinding.ItemCookieBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryColor
import io.legado.app.utils.cookieDisplay
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * Cookie查看对话框
 * 用于查看指定URL的Cookie信息
 * 可在书源编辑页面、RSS阅读页面等地方复用
 *
 * @param url 要查看Cookie的目标URL
 */
class CookieViewerDialog @JvmOverloads constructor(private val url: String = "") : BaseDialogFragment(R.layout.dialog_recycler_view),
    androidx.appcompat.widget.Toolbar.OnMenuItemClickListener {

    private val viewModel by viewModels<CookieViewerViewModel>()
    private val binding by viewBinding(DialogRecyclerViewBinding::bind)
    private val adapter by lazy { CookieAdapter(requireContext()) }

    private var values = emptyList<String>()
    private var revealed = false

    override fun onStart() {
        super.onStart()
        // 设置对话框宽度为屏幕的90%，高度自适应
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.run {
            // 设置工具栏
            toolBar.setBackgroundColor(primaryColor)
            toolBar.setTitle(R.string.view_cookie)
            toolBar.inflateMenu(R.menu.cookie_viewer)
            toolBar.setOnMenuItemClickListener(this@CookieViewerDialog)
            // 设置RecyclerView
            recyclerView.layoutManager = LinearLayoutManager(requireContext())
            recyclerView.adapter = adapter
        }
        // 加载Cookie数据并观察变化
        viewModel.loadCookies(url).observe(viewLifecycleOwner) { cookies ->
            values = cookies
            showCookies(false)
        }
    }

    private fun showCookies(reveal: Boolean) {
        revealed = reveal && values.isNotEmpty()
        val menu = binding.toolBar.menu
        menu.findItem(R.id.menu_copy_all)?.isEnabled = values.isNotEmpty()
        menu.findItem(R.id.menu_cookie_reveal)?.apply {
            isEnabled = values.isNotEmpty()
            setTitle(if (revealed) R.string.privacy_cookie_hide else R.string.privacy_cookie_show)
        }
        adapter.setItems(values.map { cookieDisplay(it, revealed) }.ifEmpty {
            listOf(getString(R.string.privacy_cookie_empty))
        })
    }

    override fun onPause() {
        if (revealed) showCookies(false)
        super.onPause()
    }

    private fun confirmCopy() {
        if (values.isEmpty()) return
        val snapshot = values
        alert(R.string.copy_all, R.string.privacy_cookie_warning) {
            positiveButton(R.string.copy) {
                val ctx = context ?: return@positiveButton
                if (values !== snapshot || !isResumed) return@positiveButton
                val clip = ClipData.newPlainText("Cookies", snapshot.joinToString("\n"))
                // Android 6 不能标记敏感剪贴板内容，仍需先显示上述确认提示。
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    clip.description.extras = PersistableBundle().apply {
                        val key = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            ClipDescription.EXTRA_IS_SENSITIVE
                        } else {
                            "android.content.extra.IS_SENSITIVE"
                        }
                        putBoolean(key, true)
                    }
                }
                val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                runCatching { clipboard.setPrimaryClip(clip) }
                    .onSuccess { ctx.toastOnUi(R.string.copy_complete) }
                    .onFailure { ctx.toastOnUi(R.string.privacy_cookie_copy_failed) }
            }
            negativeButton(R.string.cancel)
        }
    }

    /**
     * 菜单项点击处理
     */
    override fun onMenuItemClick(item: android.view.MenuItem?): Boolean {
        when (item?.itemId) {
            R.id.menu_copy_all -> confirmCopy()
            R.id.menu_cookie_reveal -> showCookies(!revealed)
            // 刷新Cookie
            R.id.menu_refresh -> {
                values = emptyList()
                showCookies(false)
                viewModel.loadCookies(url)
            }
        }
        return true
    }

    /**
     * Cookie列表适配器
     */
    inner class CookieAdapter(context: Context) :
        io.legado.app.base.adapter.RecyclerAdapter<String, ItemCookieBinding>(context) {

        override fun getViewBinding(parent: ViewGroup): ItemCookieBinding {
            return ItemCookieBinding.inflate(inflater, parent, false)
        }

        override fun convert(
            holder: io.legado.app.base.adapter.ItemViewHolder,
            binding: ItemCookieBinding,
            item: String,
            payloads: MutableList<Any>
        ) {
            binding.textView.text = item
        }

        override fun registerListener(holder: io.legado.app.base.adapter.ItemViewHolder, binding: ItemCookieBinding) {
        }
    }
}
