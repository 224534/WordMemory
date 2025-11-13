package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.sunnyweather.wordmemory.logic.model.Book

@Dao
interface BooksNamesDao {

    @Insert
    suspend fun insertBook(book: Book) : Long

//    @Update
//    suspend fun updateBook(book: WordPrefer)

    @Query("update booksNames set name = :name where id = :bookId")
    suspend fun updateBookNameById(bookId: Long, name: String)

    @Delete
    suspend fun deleteBook(book: Book)

    @Query("select * from booksNames")
    suspend fun loadAllBooks() : MutableList<Book>

    @Query("select * from booksNames where id = :bookId")
    suspend fun loadBookById(bookId : Long) : Book

    @Query("select exists(select 1 from booksNames where id = :bookId)")
    suspend fun checkBookExist(bookId: Long): Boolean

}