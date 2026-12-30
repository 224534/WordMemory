package com.sunnyweather.wordmemory.logic

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sunnyweather.wordmemory.logic.dao.BooksDao
import com.sunnyweather.wordmemory.logic.dao.WordsDao
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.Word

@Database(version = 4, entities = [Book::class, Word::class], exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun booksDao() : BooksDao
    abstract fun wordsDao() : WordsDao

    companion object {

        private var instance : AppDatabase? = null

        @Synchronized
        fun getDatabase(context: Context) : AppDatabase {
            instance?.let {
                return it
            }
            return Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "app_database")
                // 注意，修改后的WordPrefer已经没有list，不需要添加converters
                .addCallback(RootCallBack)
                .build().apply {
                    instance = this
                }
        }
    }
}

private object RootCallBack : RoomDatabase.Callback() {
    // 初始建库或更新时，向数据库中插入根目录
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        db.execSQL("insert into books (id, parentId, name, isFile) VALUES (0, -1, '我的单词本', 0)")
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("insert or ignore into books (id, parentId, name, isFile) VALUES (0, -1, '我的单词本', 0)")
    }
}