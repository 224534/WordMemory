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
class BooksDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: BooksDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    // 与生产的 RootCallBack 一致：建库时（此时外键尚未开启）写入根目录
                    db.execSQL(
                        "insert into books (id, parentId, name, isFile) values (0, -1, '根目录', 0)"
                    )
                }
            })
            .build()
        dao = db.booksDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun 插入目录项返回自增主键() = runBlocking {
        val id = dao.insertBook(Book(0, 0, "四级", false))

        assertTrue(id > 0)
        assertTrue(dao.checkBookExist(id))
    }

    @Test
    fun 按父目录查询只返回本层内容并按id升序() = runBlocking {
        val first = dao.insertBook(Book(0, 0, "目录A", false))
        dao.insertBook(Book(0, 0, "目录B", false))
        dao.insertBook(Book(0, first, "子项", true))

        val result = dao.getBooksFromDir(0)

        assertEquals(listOf("目录A", "目录B"), result.map { it.name })
        assertEquals(result.map { it.id }.sorted(), result.map { it.id })
    }

    @Test
    fun 重命名只修改名称且保留其他字段() = runBlocking {
        val id = dao.insertBook(Book(0, 0, "旧名字", false))

        dao.renameBook(id, "新名字")

        val book = dao.getBooksFromDir(0).single()
        assertEquals("新名字", book.name)
        assertEquals(0L, book.parentId)
        assertFalse(book.isFile)
    }

    @Test
    fun 删除目录后查询不到() = runBlocking {
        val id = dao.insertBook(Book(0, 0, "临时目录", false))

        dao.deleteBook(id)

        assertFalse(dao.checkBookExist(id))
        assertTrue(dao.getBooksFromDir(0).isEmpty())
    }

    @Test
    fun 存在性检查区分存在与不存在() = runBlocking {
        val id = dao.insertBook(Book(0, 0, "存在", false))

        assertTrue(dao.checkBookExist(id))
        assertTrue(dao.checkBookExist(0L)) // 根目录
        assertFalse(dao.checkBookExist(9999L))
    }

    @Test
    fun 删除父目录会级联删除子目录和其中的单词() = runBlocking {
        val parent = dao.insertBook(Book(0, 0, "父目录", false))
        val child = dao.insertBook(Book(0, parent, "子目录", false))
        val file = dao.insertBook(Book(0, child, "单词本", true))
        db.wordsDao().insertWord(Word(0, file, "apple", "苹果", false))

        dao.deleteBook(parent)

        assertFalse(dao.checkBookExist(child))
        assertFalse(dao.checkBookExist(file))
        assertTrue(db.wordsDao().getWordsFromBook(file).isEmpty())
        assertTrue(dao.checkBookExist(0L)) // 根目录不受影响
    }
}
