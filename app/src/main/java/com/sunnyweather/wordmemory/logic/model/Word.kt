package com.sunnyweather.wordmemory.logic.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.ForeignKey.Companion.CASCADE
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [Index("parentId")],
    foreignKeys = [ForeignKey(Book::class, ["id"], ["parentId"], onDelete = CASCADE)]
)
// 分别指父表类型，父表查询子表的键，对应子表的键，删除时递归删除子表
// 外键作用：设置父表与子表内容的联系，以便于能够通过父表查找子表内容
// indice作用：设置索引树。如果某个表需要大量通过某个字段组织查询，则设置成索引将会极大便利搜索效率
data class Book(
    @PrimaryKey(autoGenerate = true)
    val id : Long = 0, // id是不会变的，最后变的是整个对象，根节点固定为0
    val parentId: Long, // 根节点固定为-1
    var name: String,
    val isFile: Boolean,
    // 由于不支持移动操作，因此parentId不会变，同时文件类型也不会变，设置成val
)

@Entity(
    tableName = "words",
    indices = [Index("ownerId")],
    foreignKeys = [ForeignKey(Book::class, ["id"], ["ownerId"], onDelete = CASCADE)]
)
data class Word(
    @PrimaryKey(autoGenerate = true)
    val id : Long = 0,
    val ownerId : Long,
    var word: String = "",
    var translate: String = "",
    var isLiked: Boolean = false
    // 注意，由于sql语句中like是保留字，因此这个变量不能命名为like
)

data class Tip(var tip: String, var color: Int)
