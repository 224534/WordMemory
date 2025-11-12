package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.sunnyweather.wordmemory.logic.model.WordsList

@Dao
interface WordsListDao {

    @Insert
    suspend fun insertWordsList(wordsList: WordsList) : Long

    @Update
    suspend fun updateWordsList(wordsList: WordsList)

    @Query("delete from wordsList where bookId = :bookId")
    suspend fun deleteWordsListById(bookId: Long)
    // 无法通过实体类删除，只能使用id删除

    @Query("select * from wordsList")
    suspend fun loadAllWordsList(): List<WordsList>

    @Query("select * from wordsList where bookId = :bookId")
    suspend fun loadWordsListById(bookId : Long) : WordsList

}