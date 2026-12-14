package com.sunnyweather.wordmemory.logic

import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.logic.dao.AppDatabase
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word

object Repository {

    private val booksDao = AppDatabase.getDatabase(MyApplication.context).booksDao()
    private val wordsDao = AppDatabase.getDatabase(MyApplication.context).wordsDao()
//    private const val PRIMARY_KEY = "primary_key"
//    private const val CHANGE_KEY = "change_key"
//    private val sharePreference by lazy {
//        // 从app中懒加载
//        MyApplication.sharedPreferences
//    }

    // 单词本部分
    suspend fun insertBook(book: Book) = booksDao.insertBook(book)

    suspend fun renameBook(id: Long, name: String) = booksDao.renameBook(id, name)

    suspend fun deleteBook(id: Long) = booksDao.deleteBook(id)
    // 使用外键递归删除子目录

    suspend fun getBooksFromDir(parentId: Long) = booksDao.getBooksFromDir(parentId)

    suspend fun checkBookExist(id: Long) = booksDao.checkBookExist(id)


    // 单词表部分
    suspend fun insertWord(word: Word) = wordsDao.insertWord(word)

    suspend fun insertWordsList(wordsList: List<Word>) = wordsDao.insertWordsList(wordsList)

    suspend fun updateWord(word: Word) = wordsDao.updateWord(word)

    suspend fun setLike(id: Long, isLiked: Boolean) = wordsDao.setLike(id, isLiked)

    suspend fun deleteWord(id: Long) = wordsDao.deleteWord(id)

    suspend fun deleteByOwner(ownerId: Long) = wordsDao.deleteByOwner(ownerId)

    suspend fun getWords(ownerId: Long, like: Boolean) : MutableList<Word> {
        return if (like) wordsDao.getLikedWordsFromBook(ownerId)
        else wordsDao.getWordsFromBook(ownerId)
    }
    // 统一封装两种调用

}