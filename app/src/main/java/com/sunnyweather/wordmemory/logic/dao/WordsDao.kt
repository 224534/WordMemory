package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.sunnyweather.wordmemory.logic.model.Word

@Dao
interface WordsDao {

    @Insert
    suspend fun insertWord(word: Word) : Long

    @Insert
    suspend fun insertWordsList(wordsList: List<Word>): List<Long>

    @Update
    suspend fun updateWord(word: Word)

    @Query("update words set isLiked = :isLiked where id = :id")
    suspend fun setLike(id: Long, isLiked: Boolean)

    @Query("delete from words where id = :id")
    suspend fun deleteWord(id: Long)

    @Query("delete from words where ownerId = :ownerId")
    suspend fun deleteByOwner(ownerId: Long)

    @Query("select * from words where ownerId = :ownerId order by id")
    suspend fun getWordsFromBook(ownerId: Long): MutableList<Word>

    @Query("select * from words where ownerId = :ownerId and isLiked = 1 order by id")
    suspend fun getLikedWordsFromBook(ownerId: Long): MutableList<Word>


}