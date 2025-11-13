package com.sunnyweather.wordmemory.ui.home

import androidx.lifecycle.ViewModel
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Tip
import com.sunnyweather.wordmemory.logic.model.Word
import com.sunnyweather.wordmemory.ui.home.MainActivity.Companion.MODE_LIKE
import com.sunnyweather.wordmemory.ui.home.MainActivity.Companion.MODE_RANDOM
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainViewModel : ViewModel() {


    var isInitialized = false
    var clearEdit = false //设定清除输入框中的内容

    var bookId = -1L
    var bookName = ""
    var title = "" // 注意，title是最终展示的标题，因此不能直接使用bookName代替
    var words = mutableListOf<Word>()

    var wordsShow = mutableListOf<Word>() // 最终展示的单词列表

    var mode = 0
    var positionNow = 0

    val inputWords by lazy {
        MutableList<String>(words.size){""} //一个mainActivity只会有一个book，往大了设置准没错
    }
    val tips by lazy {
        MutableList<Tip>(words.size){ Tip("", 0) } //一个mainActivity只会有一个book，往大了设置准没错
    }

    suspend fun loadWordsList() {
        words = Repository.getWordsListById(bookId).words
        // 数据库自动切换线程，无需设置
        if(mode and MODE_LIKE != 0) {
            words.retainAll { it.like == true }
        }
        // 开启单词本的时候就应该保留收藏，设置展示单词的时候只需要实现随机
    }

    fun setWordsShow() {
        if(mode and MODE_RANDOM != 0) { //需要实现随机
            wordsShow.shuffle() // 打乱自己
        }
        else wordsShow = words.toMutableList()
        // 否则应该回到原来的顺序
    }

    fun clearChangeable() {
        if(isInitialized == true) { //一旦initialize，就一定会有book，也就一定有inputWords
            positionNow = 0
            //wordsFinal会在set时重建，不需要清空
            inputWords.replaceAll{""}
            tips.replaceAll{ Tip("", 0) }
        }
    }

    fun clearAll() {
        // 重建activity，清除全部数据防止信息泄露
        isInitialized = false
        clearEdit = false
        bookId = -1L
        bookName = ""
        title = ""
        words.clear()
        wordsShow.clear()
        mode = 0
        positionNow = 0
        inputWords.clear()
        tips.clear()
    }

}