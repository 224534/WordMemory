package com.sunnyweather.wordmemory.logic

import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word

object Repository {

    private val booksDao = AppDatabase.getDatabase(MyApplication.context).booksDao()
    private val wordsDao = AppDatabase.getDatabase(MyApplication.context).wordsDao()

    // 单词本部分
    suspend fun insertBook(book: Book) = booksDao.insertBook(book)

    suspend fun renameBook(id: Long, name: String) = booksDao.renameBook(id, name)

    suspend fun deleteBook(id: Long) = booksDao.deleteBook(id)
    // 使用外键递归删除子目录

    suspend fun getBooksFromDir(parentId: Long) = booksDao.getBooksFromDir(parentId)

    fun observeBooksFromDir(parentId: Long) = booksDao.observeBooksFromDir(parentId)

    suspend fun checkBookExist(id: Long) = booksDao.checkBookExist(id)


    // 单词表部分
    suspend fun insertWord(word: Word) = wordsDao.insertWord(word)

    suspend fun insertWordsList(wordsList: List<Word>) = wordsDao.insertWordsList(wordsList)

    suspend fun updateWord(word: Word) = wordsDao.updateWord(word)

    suspend fun setLike(id: Long, like: Boolean) = wordsDao.setLike(id, like)

    suspend fun deleteWord(id: Long) = wordsDao.deleteWord(id)

    suspend fun deleteByOwner(ownerId: Long) = wordsDao.deleteByOwner(ownerId)

    suspend fun replaceWords(ownerId: Long, wordsList: List<Word>) = wordsDao.replaceWords(ownerId, wordsList)

    suspend fun getWords(ownerId: Long, like: Boolean) =
        if (like) wordsDao.getLikedWordsFromBook(ownerId)
        else wordsDao.getWordsFromBook(ownerId)
    // 统一封装两种调用

    fun observeWords(ownerId: Long, like: Boolean) =
        if (like) wordsDao.observeLikedWordsFromBook(ownerId)
        else wordsDao.observeWordsFromBook(ownerId)

}