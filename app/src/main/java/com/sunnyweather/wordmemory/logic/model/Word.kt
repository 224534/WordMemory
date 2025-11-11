package com.sunnyweather.wordmemory.logic.model

import android.util.Log
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.logic.Repository

@Entity(tableName = "booksNames")
data class WordPrefer(var name: String) { // 只显示名字，不储存具体列表

    @PrimaryKey(autoGenerate = true)
    var id : Long = 0

}

@Entity(tableName = "wordsList")
data class WordsList(@PrimaryKey val bookId: Long, val words: MutableList<Word>)
// 分库储存内层单词列表


data class Word(var word: String = "", var translate: String = "", var like: Boolean = false) {

    var id: Long = -1L

}

data class Tip(var tip: String, var color: Int)
