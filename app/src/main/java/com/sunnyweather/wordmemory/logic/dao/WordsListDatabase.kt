package com.sunnyweather.wordmemory.logic.dao

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.sunnyweather.wordmemory.logic.model.WordsList

@Database(version = 1, entities = [WordsList::class], exportSchema = false)
@TypeConverters(WordsListConverters::class)
abstract class WordsListDatabase : RoomDatabase() {

    abstract fun wordsListDao() : WordsListDao

    companion object {

        private var instance : WordsListDatabase? = null

        @Synchronized
        fun getDatabase(context: Context) : WordsListDatabase {
            instance?.let {
                return it
            }
            return Room.databaseBuilder(context.applicationContext, WordsListDatabase::class.java, "words_list_database")
                .addTypeConverter(WordsListConverters())
                .fallbackToDestructiveMigration()
                .build().apply {
                    instance = this
                }
        }

    }

}