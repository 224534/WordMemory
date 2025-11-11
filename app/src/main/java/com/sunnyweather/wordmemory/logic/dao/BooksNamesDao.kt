package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.sunnyweather.wordmemory.logic.model.WordPrefer

@Dao
interface BooksNamesDao {

    @Insert
    suspend fun insertBook(book: WordPrefer) : Long

//    @Update
//    suspend fun updateBook(book: WordPrefer)

    @Query("update booksNames set name = :name where id = :bookId")
    suspend fun updateBookNameById(bookId: Long, name: String)

    @Delete
    suspend fun deleteBook(book: WordPrefer)

    @Query("select * from booksNames")
    suspend fun loadAllBooks() : MutableList<WordPrefer>

    @Query("select * from booksNames where id == :bookId")
    suspend fun loadBookById(bookId : Long) : WordPrefer

}