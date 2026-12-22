package io.legado.app.model

/**
 * 一个下载队列只持有一个连续窗口。调度线程取走条目后立即释放引用，
 * Room 失效回调与调度共用此锁，避免清空后又写回上一批数据。
 */
internal class ChapterWindow<T : Any>(
    private val single: (String, Int) -> T?,
    private val range: (String, Int, Int) -> Map<Int, T>,
) {
    private var owner: String? = null
    private var cached = mutableMapOf<Int, T>()
    private var last = -1
    private var next = -1

    @Synchronized
    fun clear() {
        cached.clear()
        owner = null
        last = -1
        next = -1
    }

    @Synchronized
    fun take(url: String, index: Int, pending: Set<Int>): T? {
        if (owner != url || next != index || index > last) {
            clear()
            var end = index
            while (end < Int.MAX_VALUE && end - index < 31 && end + 1 in pending) end++
            if (index == end) return single(url, index)
            cached = range(url, index, end).toMutableMap()
            owner = url
            last = end
        }
        next = index + 1
        return cached.remove(index)
    }
}
