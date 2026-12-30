package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.flow.Flow

@Dao
interface WordsDao {

    @Insert
    suspend fun insertWord(word: Word) : Long

    @Insert
    suspend fun insertWordsList(wordsList: List<Word>): List<Long>

    @Update
    suspend fun updateWord(word: Word)

    @Query("update words set `like` = :like where id = :id")
    suspend fun setLike(id: Long, like: Boolean)

    @Query("delete from words where id = :id")
    suspend fun deleteWord(id: Long)

    @Query("delete from words where ownerId = :ownerId")
    suspend fun deleteByOwner(ownerId: Long)

    @Transaction
    // 这个标记的作用是保证函数的原子性，要么全都成功，要么全都失败
    // 主要是防止光删除没插入，以及两次操作合并成一次提交，防止删除后单独提交导致界面闪烁
    suspend fun replaceWords(ownerId: Long, wordsList: List<Word>) {
        deleteByOwner(ownerId)
        insertWordsList(wordsList)
    }

    @Query("select * from words where ownerId = :ownerId order by id")
    suspend fun getWordsFromBook(ownerId: Long): MutableList<Word>

    @Query("select * from words where ownerId = :ownerId and `like` = 1 order by id")
    suspend fun getLikedWordsFromBook(ownerId: Long): MutableList<Word>

    @Query("select * from words where ownerId = :ownerId order by id")
    fun observeWordsFromBook(ownerId: Long): Flow<List<Word>>

    @Query("select * from words where ownerId = :ownerId and `like` = 1 order by id")
    fun observeLikedWordsFromBook(ownerId: Long): Flow<List<Word>>
    // 注意，使用流时，这个只是返回冷流，并不会真的读数据库，因此不需要suspend

}