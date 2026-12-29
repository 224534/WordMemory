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

        viewModel.loadBooks()
        val books = viewModel.books.awaitValue { it.size == 2 }

        assertEquals(listOf("目录A", "单词本B"), books.map { it.name })
        assertEquals(books.map { it.id }.sorted(), books.map { it.id })
    }

    @Test
    fun 重复调用loadBooks不会重复添加数据() = runBlocking {
        TestDb.insertBook(name = "目录A", isFile = false)
        val viewModel = createViewModel()

        viewModel.loadBooks()
        viewModel.books.awaitValue { it.size == 1 }
        viewModel.loadBooks()
        Thread.sleep(100)

        assertEquals(1, viewModel.books.value?.size)
    }

    @Test
    fun insertBookItem同时更新内存列表和数据库() = runBlocking {
        val viewModel = createViewModel()
        viewModel.loadBooks()
        viewModel.books.awaitValue { it.isEmpty() }

        viewModel.insertBookItem("新目录", false)
        val books = viewModel.books.awaitValue { it.size == 1 }

        assertEquals("新目录", books.single().name)
        assertFalse(books.single().isFile)
        waitUntil(description = "目录写入数据库") {
            runBlocking { Repository.getBooksFromDir(NodeIds.ROOT).size == 1 }
        }
    }

    @Test
    fun renameBookItem同时更新内存和数据库并保留其他字段() = runBlocking {
        val id = TestDb.insertBook(name = "旧名字", isFile = true)
        val viewModel = createViewModel()
        viewModel.loadBooks()
        viewModel.books.awaitValue { it.size == 1 }

        viewModel.renameBookItem(id, "新名字")
        val books = viewModel.books.awaitValue { list ->
            list.single().name == "新名字"
        }

        assertEquals("新名字", books.single().name)
        assertTrue(books.single().isFile)
        waitUntil(description = "重命名写入数据库") {
            runBlocking {
                Repository.getBooksFromDir(NodeIds.ROOT).single().name == "新名字"
            }
        }
    }

    @Test
    fun deleteBookItem会同时从内存列表和数据库移除() = runBlocking {
        val id = TestDb.insertBook(name = "待删除", isFile = false)
        TestDb.insertBook(name = "保留", isFile = true)
        val viewModel = createViewModel()
        viewModel.loadBooks()
        viewModel.books.awaitValue { it.size == 2 }

        viewModel.deleteBookItem(id)
        val books = viewModel.books.awaitValue { it.size == 1 }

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
        viewModel.loadBooks()
        viewModel.books.awaitValue { it.size == 1 }

        viewModel.deleteBookItem(folder)

        waitUntil(description = "级联删除子目录与单词") {
            runBlocking {
                !Repository.checkBookExist(file) &&
                    Repository.getWords(file, false).isEmpty()
            }
        }
    }

    @Test
    fun setSearchMsg更新关键词并触发观察者刷新() = runBlocking {
        TestDb.insertBook(name = "目录A", isFile = false)
        val viewModel = createViewModel()
        viewModel.loadBooks()
        viewModel.books.awaitValue { it.size == 1 }

        viewModel.setSearchMsg("目录")
        waitUntil(description = "搜索关键词生效") {
            viewModel.searchMessage == "目录" && viewModel.books.value != null
        }

        assertEquals("目录", viewModel.searchMessage)
    }

    @Test
    fun 收藏模式不会改变目录加载结果() = runBlocking {
        TestDb.insertBook(name = "目录A", isFile = false)
        val viewModel = createViewModel(like = true)
        viewModel.loadBooks()

        val books = viewModel.books.awaitValue { it.size == 1 }
        assertEquals("目录A", books.single().name)
        assertTrue(viewModel.like)
    }
}
