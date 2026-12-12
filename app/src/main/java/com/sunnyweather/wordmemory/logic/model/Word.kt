package com.sunnyweather.wordmemory.logic.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "booksNames")
data class Book(
    var name: String,
    var isFile: Boolean,
    @PrimaryKey(autoGenerate = true)
    var id : Long = 0,
    // 0留给根目录，但Room的特性就是从1开始，因此还是可以用0
    var filesList : MutableList<File> = mutableListOf()
    // 只储存子一层名字与类型，方便打开与点击
)

data class File(var id : Long, var name : String = "", var isFile : Boolean)

@Entity(tableName = "wordsList")
data class WordsList(@PrimaryKey val bookId: Long, val words: MutableList<Word>)
// 分库储存内层单词列表


data class Word(var word: String = "", var translate: String = "", var like: Boolean = false, var id: Long = -1L)
// 合并id，由于有些构造不需要id，因此id放在最后

data class Tip(var tip: String, var color: Int)
