package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.sunnyweather.wordmemory.logic.model.Book

@Dao
interface DirectoryDao {

    @Insert
    suspend fun insertBook(book: Book) : Long

    @Update
    suspend fun updateBook(book: Book)

    @Query("update booksNames set name = :name where id = :bookId")
    suspend fun updateBookNameById(bookId: Long, name: String)

    @Query("delete from booksNames where id = :bookId")
    suspend fun deleteBookById(bookId: Long)

//    @Query("select * from booksNames")
//    suspend fun loadAllBooks() : MutableList<Book>

    @Query("select * from booksNames where id = :bookId")
    suspend fun loadBookById(bookId : Long) : Book

    @Query("select exists(select 1 from booksNames where id = :bookId)")
    suspend fun checkBookExist(bookId: Long): Boolean

}