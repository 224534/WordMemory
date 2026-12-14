package com.sunnyweather.wordmemory.logic.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.sunnyweather.wordmemory.logic.model.Book

@Dao
interface BooksDao {

    @Insert
    suspend fun insertBook(book: Book) : Long

    @Query("update books set name = :name where id = :id")
    suspend fun renameBook(id: Long, name: String)

    @Query("delete from books where id = :id")
    suspend fun deleteBook(id: Long)

    @Query("""
        select b.id as id, b.parentId as parentId, b.name as name, b.isFile as isFile from books b where b.parentId = :parentId order by b.id
    """)
    suspend fun getBooksFromDir(parentId: Long) : MutableList<Book>

    @Query("select exists(select 1 from books where id = :bookId)")
    suspend fun checkBookExist(bookId: Long): Boolean

}