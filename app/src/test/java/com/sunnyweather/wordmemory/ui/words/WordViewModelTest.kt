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

        val state = viewModel.uiState.awaitValue { it.words.size == 2 }

        assertEquals(listOf("apple", "banana"), state.words.map { it.word })
        assertEquals(listOf("苹果", "香蕉"), state.words.map { it.translate })
        assertEquals(2, state.allWords.size)
    }

    @Test
    fun 收藏模式只加载收藏单词() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果", like = false)
        TestDb.insertWord(bookId, "banana", "香蕉", like = true)
        val viewModel = createViewModel(like = true)

        val state = viewModel.uiState.awaitValue { it.words.size == 1 }

        assertEquals("banana", state.words.single().word)
        assertEquals(1, state.allWords.size)
    }

    @Test
    fun 数据库外部新增单词会自动推送到列表() = runBlocking {
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.isEmpty() }

        // 不经过 ViewModel，直接写数据库，验证 Room Flow 的自动失效与重新发射
        TestDb.insertWord(bookId, "apple", "苹果")

        val state = viewModel.uiState.awaitValue { it.words.size == 1 }
        assertEquals("apple", state.words.single().word)
    }

    @Test
    fun insertWord会写入数据库并自动刷新列表() = runBlocking {
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.isEmpty() }

        viewModel.insertWord("apple", "苹果", false)
        val state = viewModel.uiState.awaitValue { it.words.size == 1 }

        assertEquals("apple", state.words.single().word)
        assertEquals("苹果", state.words.single().translate)
        waitUntil(description = "单词写入数据库") {
            runBlocking { Repository.getWords(bookId, false).size == 1 }
        }
    }

    @Test
    fun updateWord会更新对应单词且不影响其他单词() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        val targetId = TestDb.insertWord(bookId, "banana", "香蕉")
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.size == 2 }

        viewModel.updateWord(Word(targetId, bookId, "banana2", "香蕉2", true))
        val state = viewModel.uiState.awaitValue { state ->
            state.words.any { it.id == targetId && it.word == "banana2" }
        }

        val words = state.words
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
        viewModel.uiState.awaitValue { it.words.size == 2 }

        viewModel.setLike(a, true)
        val state = viewModel.uiState.awaitValue { state ->
            state.words.first { it.id == a }.like
        }

        assertTrue(state.words.first { it.id == a }.like)
        assertFalse(state.words.first { it.id == b }.like)
        waitUntil(description = "收藏状态写入数据库") {
            runBlocking {
                Repository.getWords(bookId, false).first { it.id == a }.like
            }
        }
    }

    @Test
    fun deleteWord会从列表和数据库移除() = runBlocking {
        val a = TestDb.insertWord(bookId, "apple", "苹果")
        TestDb.insertWord(bookId, "banana", "香蕉")
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.size == 2 }

        viewModel.deleteWord(a)
        val state = viewModel.uiState.awaitValue { it.words.size == 1 }

        assertEquals("banana", state.words.single().word)
        waitUntil(description = "删除写入数据库") {
            runBlocking { Repository.getWords(bookId, false).none { it.id == a } }
        }
    }

    @Test
    fun insertWordsList会批量写入并自动刷新列表() = runBlocking {
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.isEmpty() }

        viewModel.insertWordsList(
            listOf(
                Word(0, bookId, "a", "甲", false),
                Word(0, bookId, "b", "乙", true)
            )
        )
        val state = viewModel.uiState.awaitValue { it.words.size == 2 }

        assertEquals(listOf("a", "b"), state.words.map { it.word })
        waitUntil(description = "批量写入数据库") {
            runBlocking { Repository.getWords(bookId, false).size == 2 }
        }
    }

    @Test
    fun replaceWords会清空原单词并替换为新列表() = runBlocking {
        TestDb.insertWord(bookId, "old", "旧")
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.size == 1 }

        viewModel.replaceWords(
            listOf(
                Word(0, bookId, "new1", "新1", false),
                Word(0, bookId, "new2", "新2", false)
            )
        )
        val state = viewModel.uiState.awaitValue { state ->
            state.words.map { it.word } == listOf("new1", "new2")
        }

        assertEquals(listOf("new1", "new2"), state.words.map { it.word })
        waitUntil(description = "数据库完成替换") {
            runBlocking {
                Repository.getWords(bookId, false).map { it.word } == listOf("new1", "new2")
            }
        }
    }

    @Test
    fun setSearchMsg按单词或翻译过滤且清空后恢复全部() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        TestDb.insertWord(bookId, "banana", "香蕉")
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.size == 2 }

        viewModel.setSearchMsg("app")
        val filtered = viewModel.uiState.awaitValue {
            it.words.map { w -> w.word } == listOf("apple")
        }
        assertEquals(listOf("apple"), filtered.words.map { it.word })
        // 搜索只影响可见列表，全量列表应保持不变
        assertEquals(2, filtered.allWords.size)

        viewModel.setSearchMsg("香蕉")
        viewModel.uiState.awaitValue { it.words.map { w -> w.word } == listOf("banana") }

        viewModel.setSearchMsg("")
        viewModel.uiState.awaitValue { it.words.size == 2 }
        Unit
    }

    @Test
    fun getWords始终返回全量单词() = runBlocking {
        TestDb.insertWord(bookId, "apple", "苹果")
        TestDb.insertWord(bookId, "banana", "香蕉")
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.words.size == 2 }

        viewModel.setSearchMsg("app")
        viewModel.uiState.awaitValue { it.words.map { w -> w.word } == listOf("apple") }

        // 即使处于搜索过滤状态，批量导入也需要完整单词列表
        assertEquals(listOf("apple", "banana"), viewModel.getWords().map { it.word })
    }
}
