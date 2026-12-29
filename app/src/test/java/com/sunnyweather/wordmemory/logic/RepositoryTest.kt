package com.sunnyweather.wordmemory.logic

import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.TestDb
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class RepositoryTest {

    @Before
    fun setUp() {
        TestDb.reset()
    }

    @Test
    fun 建库后存在根节点() = runBlocking {
        assertTrue(Repository.checkBookExist(NodeIds.ROOT))
        val roots = Repository.getBooksFromDir(-1L)
        assertEquals(listOf(NodeIds.ROOT), roots.map { it.id })
        assertEquals("我的单词本", roots.single().name)
        assertFalse(roots.single().isFile)
    }

    @Test
    fun 目录增删改查链路() = runBlocking {
        val folderId = Repository.insertBook(Book(0, NodeIds.ROOT, "四级", false))
        val fileId = Repository.insertBook(Book(0, folderId, "高频词", true))

        assertEquals(listOf("四级"), Repository.getBooksFromDir(NodeIds.ROOT).map { it.name })
        assertEquals(listOf("高频词"), Repository.getBooksFromDir(folderId).map { it.name })
        assertTrue(Repository.checkBookExist(fileId))

        Repository.renameBook(fileId, "核心词")
        assertEquals("核心词", Repository.getBooksFromDir(folderId).single().name)

        Repository.deleteBook(folderId)
        assertFalse(Repository.checkBookExist(folderId))
        assertFalse(Repository.checkBookExist(fileId))
    }

    @Test
    fun 单词增删改查与收藏筛选链路() = runBlocking {
        val fileId = Repository.insertBook(Book(0, NodeIds.ROOT, "单词本", true))
        val appleId = Repository.insertWord(Word(0, fileId, "apple", "苹果", false))
        Repository.insertWordsList(
            listOf(
                Word(0, fileId, "banana", "香蕉", true),
                Word(0, fileId, "cat", "猫", true)
            )
        )

        assertEquals(3, Repository.getWords(fileId, false).size)
        assertEquals(listOf("banana", "cat"), Repository.getWords(fileId, true).map { it.word })

        Repository.setLike(appleId, true)
        assertEquals(3, Repository.getWords(fileId, true).size)

        Repository.updateWord(Word(appleId, fileId, "apple2", "苹果2", false))
        val updated = Repository.getWords(fileId, false).first { it.id == appleId }
        assertEquals("apple2", updated.word)
        assertEquals("苹果2", updated.translate)
        assertFalse(updated.like)

        Repository.deleteWord(appleId)
        assertTrue(Repository.getWords(fileId, false).none { it.id == appleId })
    }

    @Test
    fun 按单词本批量删除不影响其他单词本() = runBlocking {
        val bookA = Repository.insertBook(Book(0, NodeIds.ROOT, "A", true))
        val bookB = Repository.insertBook(Book(0, NodeIds.ROOT, "B", true))
        Repository.insertWord(Word(0, bookA, "a", "甲", false))
        Repository.insertWord(Word(0, bookB, "b", "乙", false))

        Repository.deleteByOwner(bookA)

        assertTrue(Repository.getWords(bookA, false).isEmpty())
        assertEquals(1, Repository.getWords(bookB, false).size)
    }

    @Test
    fun 删除单词本会级联删除其中单词() = runBlocking {
        val fileId = Repository.insertBook(Book(0, NodeIds.ROOT, "单词本", true))
        Repository.insertWord(Word(0, fileId, "apple", "苹果", false))

        Repository.deleteBook(fileId)

        assertFalse(Repository.checkBookExist(fileId))
        assertTrue(Repository.getWords(fileId, false).isEmpty())
    }
}
