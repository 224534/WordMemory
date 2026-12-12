package com.sunnyweather.wordmemory.logic.dao

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sunnyweather.wordmemory.logic.model.Book

@Database(version = 2, entities = [Book::class], exportSchema = false)
@TypeConverters(DirectoryConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun booksNamesDao() : DirectoryDao

    companion object {

        private var instance : AppDatabase? = null

        @Synchronized
        fun getDatabase(context: Context) : AppDatabase {
            instance?.let {
                return it
            }
            return Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "app_database")
                // 注意，修改后的WordPrefer已经没有list，不需要添加converters
                .fallbackToDestructiveMigration()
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
        db.execSQL("insert into booksNames (id, name, isFile, filesList) VALUES (0, '根目录', 0, '[]')")
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        db.execSQL("insert or ignore into booksNames (id, name, isFile, filesList) VALUES (0, '根目录', 0, '[]')")
    }
}