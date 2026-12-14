package com.sunnyweather.wordmemory.ui.home

import com.sunnyweather.wordmemory.logic.model.Tip
import com.sunnyweather.wordmemory.logic.model.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MainViewModelTest {

    private lateinit var viewModel: MainViewModel

    @Before
    fun setUp() {
        viewModel = MainViewModel()
    }

    private fun word(id: Long, text: String) = Word(id, 1L, text, "译-$text", false)

    private fun fillWords(count: Int) {
        viewModel.words = MutableList(count) { word(it + 1L, "w${it + 1}") }
    }

    @Test
    fun 模式常量用互不重叠的二进制位表示() {
        assertEquals(1, MainActivity.MODE_MEMORY)
        assertEquals(2, MainActivity.MODE_RANDOM)
        assertEquals(4, MainActivity.MODE_LIKE)
        assertEquals(
            7,
            MainActivity.MODE_MEMORY or MainActivity.MODE_RANDOM or MainActivity.MODE_LIKE
        )
    }

    @Test
    fun 切换模式位只影响对应的那一位() {
        viewModel.mode = 0

        viewModel.mode = viewModel.mode xor MainActivity.MODE_LIKE
        assertEquals(MainActivity.MODE_LIKE, viewModel.mode)

        viewModel.mode = viewModel.mode xor MainActivity.MODE_RANDOM
        assertEquals(MainActivity.MODE_LIKE or MainActivity.MODE_RANDOM, viewModel.mode)
        assertEquals(0, viewModel.mode and MainActivity.MODE_MEMORY)

        viewModel.mode = viewModel.mode xor MainActivity.MODE_LIKE
        assertEquals(MainActivity.MODE_RANDOM, viewModel.mode)
    }

    @Test
    fun 顺序模式下展示列表是原列表的独立副本() {
        fillWords(3)
        viewModel.mode = 0

        viewModel.setWordsShow()

        assertEquals(listOf(1L, 2L, 3L), viewModel.wordsShow.map { it.id })
        // 清空展示列表不能反过来影响原始单词表
        viewModel.wordsShow.clear()
        assertEquals(3, viewModel.words.size)
    }

    @Test
    fun 随机模式只重排已展示列表且元素不丢失() {
        fillWords(10)
        viewModel.mode = 0
        viewModel.setWordsShow()
        val before = viewModel.wordsShow.map { it.id }.sorted()

        viewModel.mode = MainActivity.MODE_RANDOM
        viewModel.setWordsShow()

        assertEquals(10, viewModel.wordsShow.size)
        assertEquals(before, viewModel.wordsShow.map { it.id }.sorted())
    }

    @Test
    fun 未初始化时清空可变数据不改变任何状态() {
        fillWords(3)
        viewModel.isInitialized = false
        viewModel.positionNow = 2
        viewModel.inputWords[0] = "已经输入的内容"

        viewModel.clearChangeable()

        assertEquals(2, viewModel.positionNow)
        assertEquals("已经输入的内容", viewModel.inputWords[0])
    }

    @Test
    fun 已初始化时清空可变数据会重置位置输入与提示() {
        fillWords(3)
        viewModel.isInitialized = true
        viewModel.positionNow = 2
        viewModel.inputWords[1] = "abc"
        viewModel.tips[1] = Tip("错误", 9)

        viewModel.clearChangeable()

        assertEquals(0, viewModel.positionNow)
        assertTrue(viewModel.inputWords.all { it.isEmpty() })
        assertTrue(viewModel.tips.all { it.tip.isEmpty() && it.color == 0 })
    }

    @Test
    fun 输入列表与提示列表长度跟随单词数() {
        fillWords(4)

        assertEquals(4, viewModel.inputWords.size)
        assertEquals(4, viewModel.tips.size)
        assertTrue(viewModel.inputWords.all { it.isEmpty() })
    }

    @Test
    fun 清空全部时恢复初始状态() {
        fillWords(2)
        viewModel.isInitialized = true
        viewModel.clearEdit = true
        viewModel.bookId = 8L
        viewModel.bookName = "四级"
        viewModel.title = "四级"
        viewModel.mode = MainActivity.MODE_LIKE
        viewModel.positionNow = 1
        viewModel.setWordsShow()
        viewModel.inputWords[0] = "flag"
        viewModel.tips[0] = Tip("提示", 3)

        viewModel.clearAll()

        assertFalse(viewModel.isInitialized)
        assertFalse(viewModel.clearEdit)
        assertEquals(-1L, viewModel.bookId)
        assertEquals("", viewModel.bookName)
        assertEquals("", viewModel.title)
        assertEquals(0, viewModel.mode)
        assertEquals(0, viewModel.positionNow)
        assertTrue(viewModel.words.isEmpty())
        assertTrue(viewModel.wordsShow.isEmpty())
        assertTrue(viewModel.inputWords.isEmpty())
        assertTrue(viewModel.tips.isEmpty())
    }
}
