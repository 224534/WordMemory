package com.sunnyweather.wordmemory.ui.words

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.sunnyweather.wordmemory.TestDb
import com.sunnyweather.wordmemory.awaitValue
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Word
import com.sunnyweather.wordmemory.waitUntil
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class WordViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private var bookId = 0L

    @Before
    fun setUp() {
        TestDb.reset()
        bookId = runBlocking { TestDb.insertBook(name = "单词本", isFile = true) }
    }

    private fun createViewModel(like: Boolean = false) =
        WordViewModel(bookId, "单词本", like)

    @Test
    fun 初始加载读取数据库中的全部单词() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        TestDb.insertWord(bookId, "banana", "香蕉", like = true)
        val viewModel = createViewModel()

        viewModel.loadWords()
        val words = viewModel.wordsList.awaitValue { it.size == 2 }

        assertEquals(listOf("apple", "banana"), words.map { it.word })
        assertEquals(listOf("苹果", "香蕉"), words.map { it.translate })
    }

    @Test
    fun 收藏模式只加载收藏单词() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果", like = false)
        TestDb.insertWord(bookId, "banana", "香蕉", like = true)
        val viewModel = createViewModel(like = true)

        viewModel.loadWords()
        val words = viewModel.wordsList.awaitValue { it.size == 1 }

        assertEquals("banana", words.single().word)
    }

    @Test
    fun 重复调用loadWords不会重复添加数据() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        val viewModel = createViewModel()

        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 1 }
        viewModel.loadWords()
        Thread.sleep(100)

        assertEquals(1, viewModel.wordsList.value?.size)
    }

    @Test
    fun insertWord同时更新内存列表和数据库() = runBlocking {
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.isEmpty() }

        viewModel.insertWord("apple", "苹果", false)
        val words = viewModel.wordsList.awaitValue { it.size == 1 }

        assertEquals("apple", words.single().word)
        waitUntil(description = "单词写入数据库") {
            runBlocking { Repository.getWords(bookId, false).size == 1 }
        }
    }

    @Test
    fun updateWord会更新对应单词且不影响其他单词() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        val targetId = TestDb.insertWord(bookId, "banana", "香蕉")
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 2 }

        viewModel.updateWord(Word(targetId, bookId, "banana2", "香蕉2", true))
        val words = viewModel.wordsList.awaitValue { list ->
            list.any { it.id == targetId && it.word == "banana2" }
        }

        assertEquals("apple", words.first { it.id != targetId }.word)
        val updated = words.first { it.id == targetId }
        assertEquals("banana2", updated.word)
        assertEquals("香蕉2", updated.translate)
        assertTrue(updated.like)
        waitUntil(description = "更新写入数据库") {
            runBlocking {
                Repository.getWords(bookId, false)
                    .first { it.id == targetId }
                    .let { it.word == "banana2" && it.translate == "香蕉2" && it.like }
            }
        }
    }

    @Test
    fun setLike只修改目标单词的收藏状态() = runBlocking {
        val a = TestDb.insertWord(bookId, "apple", "苹果", like = false)
        val b = TestDb.insertWord(bookId, "banana", "香蕉", like = false)
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 2 }

        viewModel.setLike(a, true)
        val words = viewModel.wordsList.awaitValue { list ->
            list.first { it.id == a }.like
        }

        assertTrue(words.first { it.id == a }.like)
        assertFalse(words.first { it.id == b }.like)
        waitUntil(description = "收藏状态写入数据库") {
            runBlocking {
                Repository.getWords(bookId, false).first { it.id == a }.like
            }
        }
    }

    @Test
    fun deleteWord会同时从内存列表和数据库移除() = runBlocking {
        val a = TestDb.insertWord(bookId, "apple", "苹果")
        TestDb.insertWord(bookId, "banana", "香蕉")
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 2 }

        viewModel.deleteWord(a)
        val words = viewModel.wordsList.awaitValue { it.size == 1 }

        assertEquals("banana", words.single().word)
        waitUntil(description = "删除写入数据库") {
            runBlocking { Repository.getWords(bookId, false).none { it.id == a } }
        }
    }

    @Test
    fun insertWordsList会批量写入并重新加载列表() = runBlocking {
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.isEmpty() }

        viewModel.insertWordsList(
            mutableListOf(
                Word(0, bookId, "a", "甲", false),
                Word(0, bookId, "b", "乙", true)
            )
        )
        val words = viewModel.wordsList.awaitValue { it.size == 2 }

        assertEquals(listOf("a", "b"), words.map { it.word })
        assertEquals(2, Repository.getWords(bookId, false).size)
    }

    @Test
    fun replaceWords会清空原单词并替换为新列表() = runBlocking {
        TestDb.insertWord(bookId, "old", "旧")
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 1 }

        viewModel.replaceWords(
            mutableListOf(
                Word(0, bookId, "new1", "新1", false),
                Word(0, bookId, "new2", "新2", false)
            )
        )
        val words = viewModel.wordsList.awaitValue { list ->
            list.map { it.word } == listOf("new1", "new2")
        }

        assertEquals(listOf("new1", "new2"), words.map { it.word })
        waitUntil(description = "数据库完成替换") {
            runBlocking {
                Repository.getWords(bookId, false).map { it.word } == listOf("new1", "new2")
            }
        }
    }

    @Test
    fun reloadWords会重新从数据库读取并覆盖内存列表() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 1 }

        TestDb.insertWord(bookId, "banana", "香蕉")
        runBlocking { viewModel.reloadWords() }

        assertEquals(listOf("apple", "banana"), viewModel.wordsList.value?.map { it.word })
    }

    @Test
    fun getWords返回的是独立副本() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 1 }

        val copy = viewModel.getWords()
        copy.clear()

        assertEquals(1, viewModel.wordsList.value?.size)
        assertEquals("apple", viewModel.wordsList.value?.single()?.word)
    }

    @Test
    fun setSearchMsg更新关键词并触发观察者刷新() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        val viewModel = createViewModel()
        viewModel.loadWords()
        viewModel.wordsList.awaitValue { it.size == 1 }

        viewModel.setSearchMsg("app")
        waitUntil(description = "搜索关键词生效") {
            viewModel.searchMessage == "app" && viewModel.wordsList.value != null
        }

        assertEquals("app", viewModel.searchMessage)
    }
}
