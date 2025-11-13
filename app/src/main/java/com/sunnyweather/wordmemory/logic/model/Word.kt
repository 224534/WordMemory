package com.sunnyweather.wordmemory.logic.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "booksNames")
data class Book(var name: String) { // 只显示名字，不储存具体列表

    @PrimaryKey(autoGenerate = true)
    var id : Long = 0

}

@Entity(tableName = "wordsList")
data class WordsList(@PrimaryKey val bookId: Long, val words: MutableList<Word>)
// 分库储存内层单词列表


data class Word(var word: String = "", var translate: String = "", var like: Boolean = false, var id: Long = -1L)
// 合并id，由于有些构造不需要id，因此id放在最后

data class Tip(var tip: String, var color: Int)
