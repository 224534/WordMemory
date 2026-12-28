package com.sunnyweather.wordmemory.logic.dao

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.sunnyweather.wordmemory.logic.AppDatabase
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WordsDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var wordsDao: WordsDao
    private var bookA = 0L
    private var bookB = 0L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    db.execSQL(
                        "insert into books (id, parentId, name, isFile) values (0, -1, '根目录', 0)"
                    )
                }
            })
            .build()
        wordsDao = db.wordsDao()
        runBlocking {
            bookA = db.booksDao().insertBook(Book(0, 0, "单词本A", true))
            bookB = db.booksDao().insertBook(Book(0, 0, "单词本B", true))
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun 插入单词返回自增主键且默认不收藏() = runBlocking {
        val id = wordsDao.insertWord(Word(0, bookA, "apple", "苹果", false))

        assertTrue(id > 0)
        val saved = wordsDao.getWordsFromBook(bookA).single()
        assertEquals("apple", saved.word)
        assertEquals("苹果", saved.translate)
        assertFalse(saved.like)
    }

    @Test
    fun 批量插入返回全部主键() = runBlocking {
        val ids = wordsDao.insertWordsList(
            listOf(
                Word(0, bookA, "a", "甲", false),
                Word(0, bookA, "b", "乙", false),
                Word(0, bookA, "c", "丙", true)
            )
        )

        assertEquals(3, ids.size)
        assertEquals(3, ids.distinct().size)
        assertEquals(3, wordsDao.getWordsFromBook(bookA).size)
    }

    @Test
    fun 按单词本查询只返回本本内容并按id升序() = runBlocking {
        wordsDao.insertWordsList(
            listOf(
                Word(0, bookA, "a", "甲", false),
                Word(0, bookA, "b", "乙", false)
            )
        )
        wordsDao.insertWord(Word(0, bookB, "c", "丙", false))

        val result = wordsDao.getWordsFromBook(bookA)

        assertEquals(listOf("a", "b"), result.map { it.word })
        assertEquals(result.map { it.id }.sorted(), result.map { it.id })
    }

    @Test
    fun 收藏查询只返回收藏的单词() = runBlocking {
        wordsDao.insertWordsList(
            listOf(
                Word(0, bookA, "a", "甲", false),
                Word(0, bookA, "b", "乙", true),
                Word(0, bookA, "c", "丙", true)
            )
        )

        val liked = wordsDao.getLikedWordsFromBook(bookA)

        assertEquals(listOf("b", "c"), liked.map { it.word })
        assertTrue(liked.all { it.like })
    }

    @Test
    fun 设置收藏状态只影响目标单词() = runBlocking {
        val a = wordsDao.insertWord(Word(0, bookA, "a", "甲", false))
        val b = wordsDao.insertWord(Word(0, bookA, "b", "乙", false))

        wordsDao.setLike(a, true)

        val saved = wordsDao.getWordsFromBook(bookA)
        assertTrue(saved.first { it.id == a }.like)
        assertFalse(saved.first { it.id == b }.like)
    }

    @Test
    fun 更新单词会覆盖单词内容与翻译() = runBlocking {
        val id = wordsDao.insertWord(Word(0, bookA, "a", "甲", false))
        val saved = wordsDao.getWordsFromBook(bookA).single()

        wordsDao.updateWord(saved.copy(word = "abc", translate = "甲乙丙", like = true))

        val updated = wordsDao.getWordsFromBook(bookA).single()
        assertEquals(id, updated.id)
        assertEquals("abc", updated.word)
        assertEquals("甲乙丙", updated.translate)
        assertTrue(updated.like)
    }

    @Test
    fun 删除单词只删除指定项() = runBlocking {
        val a = wordsDao.insertWord(Word(0, bookA, "a", "甲", false))
        val b = wordsDao.insertWord(Word(0, bookA, "b", "乙", false))

        wordsDao.deleteWord(a)

        assertEquals(listOf(b), wordsDao.getWordsFromBook(bookA).map { it.id })
    }

    @Test
    fun 按单词本批量删除不影响其他单词本() = runBlocking {
        wordsDao.insertWord(Word(0, bookA, "a", "甲", false))
        wordsDao.insertWord(Word(0, bookA, "b", "乙", false))
        wordsDao.insertWord(Word(0, bookB, "c", "丙", false))

        wordsDao.deleteByOwner(bookA)

        assertTrue(wordsDao.getWordsFromBook(bookA).isEmpty())
        assertEquals(1, wordsDao.getWordsFromBook(bookB).size)
    }
}
