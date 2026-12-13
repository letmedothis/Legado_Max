package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [mergeFilteredOrder] 拖动排序后把筛选子集的顺序并回完整列表的单元测试。
 *
 * 列表处于搜索过滤状态时只包含部分条目，重排只能回填这些条目占用的槽位，
 * 未出现在子集里的条目保持原相对顺序。
 */
class FilteredOrderTest {

    private data class Rule(val id: String, val sortOrder: Int)

    @Test
    fun `未筛选时按拖动后的顺序整体重排`() {
        val all = listOf("a", "b", "c", "d")
        val merged = mergeFilteredOrder(all, listOf("c", "a", "d", "b")) { it }
        assertEquals(listOf("c", "a", "d", "b"), merged)
    }

    @Test
    fun `筛选状态下只回填筛出条目占用的槽位`() {
        val all = listOf("a", "b", "c", "d", "e")
        // 搜索只筛出 b、d，拖动后 d 排到 b 前面
        val merged = mergeFilteredOrder(all, listOf("d", "b")) { it }
        assertEquals(listOf("a", "d", "c", "b", "e"), merged)
    }

    @Test
    fun `已删除或重复的条目被忽略`() {
        val all = listOf("a", "b", "c")
        // x 在拖动期间被删除；b 重复出现
        val merged = mergeFilteredOrder(all, listOf("c", "x", "b", "b")) { it }
        assertEquals(listOf("a", "c", "b"), merged)
    }

    @Test
    fun `回填的是完整列表里的最新条目而不是拖动列表里的旧条目`() {
        val all = listOf(Rule("a", 0), Rule("b", 1), Rule("c", 2))
        // 列表页持有的还是上次读取的旧对象，拖动后顺序为 c、a
        val stale = listOf(Rule("a", 9), Rule("c", 9))
        val merged = mergeFilteredOrder(all, stale) { it.id }
        assertEquals(listOf("c", "b", "a"), merged.map { it.id })
        assertEquals(listOf(2, 1, 0), merged.map { it.sortOrder })
    }
}
