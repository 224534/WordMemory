package com.sunnyweather.wordmemory.logic

import android.util.Log
import androidx.core.content.edit
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.logic.dao.AppDatabase
import com.sunnyweather.wordmemory.logic.dao.WordsListDatabase
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.WordsList

object Repository {

    private val booksNamesDao = AppDatabase.getDatabase(MyApplication.context).booksNamesDao()
    private val wordsListDao = WordsListDatabase.getDatabase(MyApplication.context).wordsListDao()
    private const val PRIMARY_KEY = "primary_key"
    private const val CHANGE_KEY = "change_key"
    private val sharePreference by lazy {
        // 从app中懒加载
        MyApplication.sharedPreferences
    }

    suspend fun getBook(id : Long) = booksNamesDao.loadBookById(id) // 获取目录项

    suspend fun updateBookItem(book: Book) = booksNamesDao.updateBook(book)

    suspend fun insertBookItem(bookName: String, isFile: Boolean) : Long {
        val bookId = booksNamesDao.insertBook(Book(bookName, isFile))
        if(isFile) {
            // 获取单词本id，用于新建wordsList
            // 只有文件项有单词表，目录项没有
            wordsListDao.insertWordsList(WordsList(bookId, mutableListOf()))
        }
        return bookId
    }
    //新建时什么都没有，直接传入名字即可

    suspend fun updateBookNameById(bookId: Long, name: String) {
        booksNamesDao.updateBookNameById(bookId, name)
    }

    suspend fun checkBookExist(bookId: Long): kotlin.Boolean {
        return booksNamesDao.checkBookExist(bookId)
    }

    suspend fun deleteBookItemById(bookId: Long) {
        wordsListDao.deleteWordsListById(bookId)
        // 为防止数据泄露，先删除单词本里的单词
        booksNamesDao.deleteBookById(bookId)
    }

    suspend fun getAllWordsList(): List<WordsList> {
        return wordsListDao.loadAllWordsList()
    }

    suspend fun getWordsListById(bookId: Long): WordsList {
        return wordsListDao.loadWordsListById(bookId)
    }

    suspend fun updateWordsListById(wordsList: WordsList) {
        wordsListDao.updateWordsList(wordsList)
    }

    fun loadPrimaryKey(): Long { // 加载主键并返回
        val isChange = sharePreference.getBoolean(CHANGE_KEY, true)
        if(isChange) {
            Log.d("Repository", "变量发生错误")
            return -1L
        }
        // 已经改变过，只能重新计算

        val primaryKey = sharePreference.getLong(PRIMARY_KEY, -1L)
        Log.d("Repository", "从数据库加载变量成功")
        return primaryKey
    }

    fun setChange() {
        sharePreference.edit {
            putBoolean(CHANGE_KEY, true)
        }
    }

    fun savePrimaryKey(primaryKey: Long) {
        sharePreference.edit {
            putLong(PRIMARY_KEY, primaryKey)
            putBoolean(CHANGE_KEY, false)
            //保存后就能认为没有改过
        }
    }

}