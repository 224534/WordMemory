package com.sunnyweather.wordmemory.ui.books

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.TestDb
import com.sunnyweather.wordmemory.awaitValue
import com.sunnyweather.wordmemory.logic.Repository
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
class BookViewModelTest {

    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    @Before
    fun setUp() {
        TestDb.reset()
    }

    private fun createViewModel(
        parentId: Long = NodeIds.ROOT,
        like: Boolean = false
    ) = BookViewModel(parentId, "我的单词本", like)

    @Test
    fun 初始加载只返回当前目录下的子项并按id升序() = runBlocking {
        val folder = TestDb.insertBook(name = "目录A", isFile = false)
        TestDb.insertBook(name = "单词本B", isFile = true)
        TestDb.insertBook(parentId = folder, name = "子项", isFile = true)
        val viewModel = createViewModel()

        val books = viewModel.uiState.awaitValue { it.books.size == 2 }.books

        assertEquals(listOf("目录A", "单词本B"), books.map { it.name })
        assertEquals(books.map { it.id }.sorted(), books.map { it.id })
    }

    @Test
    fun 数据库外部新增目录项会自动推送到列表() = runBlocking {
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.books.isEmpty() }

        TestDb.insertBook(name = "新目录", isFile = false)

        val books = viewModel.uiState.awaitValue { it.books.size == 1 }.books
        assertEquals("新目录", books.single().name)
    }

    @Test
    fun insertBookItem会写入数据库并自动刷新列表() = runBlocking {
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.books.isEmpty() }

        viewModel.insertBookItem("新目录", false)
        val books = viewModel.uiState.awaitValue { it.books.size == 1 }.books

        assertEquals("新目录", books.single().name)
        assertFalse(books.single().isFile)
        waitUntil(description = "目录写入数据库") {
            runBlocking { Repository.getBooksFromDir(NodeIds.ROOT).size == 1 }
        }
    }

    @Test
    fun renameBookItem会更新名称并保留其他字段() = runBlocking {
        val id = TestDb.insertBook(name = "旧名字", isFile = true)
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.books.size == 1 }

        viewModel.renameBookItem(id, "新名字")
        val books = viewModel.uiState.awaitValue { state ->
            state.books.single().name == "新名字"
        }.books

        assertEquals("新名字", books.single().name)
        assertTrue(books.single().isFile)
        waitUntil(description = "重命名写入数据库") {
            runBlocking {
                Repository.getBooksFromDir(NodeIds.ROOT).single().name == "新名字"
            }
        }
    }

    @Test
    fun deleteBookItem会从列表和数据库移除() = runBlocking {
        val id = TestDb.insertBook(name = "待删除", isFile = false)
        TestDb.insertBook(name = "保留", isFile = true)
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.books.size == 2 }

        viewModel.deleteBookItem(id)
        val books = viewModel.uiState.awaitValue { it.books.size == 1 }.books

        assertEquals("保留", books.single().name)
        waitUntil(description = "删除写入数据库") {
            runBlocking {
                Repository.getBooksFromDir(NodeIds.ROOT).none { it.id == id }
            }
        }
    }

    @Test
    fun 删除目录会级联删除其下单词() = runBlocking {
        val folder = TestDb.insertBook(name = "目录", isFile = false)
        val file = TestDb.insertBook(parentId = folder, name = "单词本", isFile = true)
        TestDb.insertWord(file, "apple", "苹果")
        val viewModel = createViewModel(parentId = folder)
        viewModel.uiState.awaitValue { it.books.size == 1 }

        viewModel.deleteBookItem(folder)

        waitUntil(description = "级联删除子目录与单词") {
            runBlocking {
                !Repository.checkBookExist(file) &&
                    Repository.getWords(file, false).isEmpty()
            }
        }
    }

    @Test
    fun setSearchMsg按名称过滤且清空后恢复全部() = runBlocking {
        TestDb.insertBook(name = "目录A", isFile = false)
        TestDb.insertBook(name = "目录B", isFile = false)
        TestDb.insertBook(name = "单词本C", isFile = true)
        val viewModel = createViewModel()
        viewModel.uiState.awaitValue { it.books.size == 3 }

        viewModel.setSearchMsg("目录")
        val filtered = viewModel.uiState.awaitValue { state ->
            state.books.map { it.name } == listOf("目录A", "目录B")
        }
        assertEquals(listOf("目录A", "目录B"), filtered.books.map { it.name })

        viewModel.setSearchMsg("不存在")
        viewModel.uiState.awaitValue { it.books.isEmpty() }

        viewModel.setSearchMsg("")
        viewModel.uiState.awaitValue { it.books.size == 3 }
        Unit
    }

    @Test
    fun 收藏模式不会改变目录加载结果() = runBlocking {
        TestDb.insertBook(name = "目录A", isFile = false)
        val viewModel = createViewModel(like = true)

        val books = viewModel.uiState.awaitValue { it.books.size == 1 }.books
        assertEquals("目录A", books.single().name)
        assertTrue(viewModel.like)
    }
}
