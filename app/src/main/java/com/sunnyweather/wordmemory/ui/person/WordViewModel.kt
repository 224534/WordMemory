package com.sunnyweather.wordmemory.ui.person

import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Word
import com.sunnyweather.wordmemory.logic.model.WordsList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

class WordViewModel(val bookId: Long) : ViewModel() {
    // word页面从单词本中进来，则一定找得到book的id，不可能为空
    // 同时，word页面并没有放置修改bookName的组件，因此，在所有与word有关的类中，只需要使用WordsList，不需要使用WordPrefer

    var likeOrNot = false
    var bookName = ""
    var primaryKey = -1L
    // 上面的需要在初始建立时赋值

    var isInitialized = false
    private var isUpdate = false
    private var isSetPrimaryKeyChange = false

    companion object {
        const val IMMI_SAVE = 0
        const val PAUSE = 1
        const val STOP = 2
    }

    val wordsList : LiveData<MutableList<Word>>
        get() = _wordsList

    private var _wordsList = MutableLiveData<MutableList<Word>>() //因为所有数据都是先改book的value然后上传数据库，因此value一定不会落后
    private var words = mutableListOf<Word>() // 缓存一份

//    init {
//        _book.value = Repository.getBookById(bookId)
//        bookValue = _book.value!!
//    }

    fun loadWords() {
        if(_wordsList.value == null) {
            viewModelScope.launch(Dispatchers.IO) {
                words = Repository.getWordsListById(bookId).words
                _wordsList.postValue(words)
            }
        }
    }

    fun loadPrimaryKey() {
        viewModelScope.launch(Dispatchers.IO) {
            primaryKey = Repository.loadPrimaryKey()
            if(primaryKey == -1L) {
                Log.d("WordViewModel", "主键发生错误，需要重新计算")
                // 主键为-1表示无法正确加载，必须全部重新计算
                primaryKey = calculatePrimaryKey()
            }
        }
    }

    fun getWords() = words
    // 所有wordsList的改变都要通过words，因此直接返回words即可

    fun deleteWord(id: Long) {
        words.removeIf { it.id == id }
        _wordsList.value = words
        isUpdate = true
    }

    fun deleteAllWords() {
        words.clear()
        _wordsList.value = words
        isUpdate = true
    }

    fun updateWord(word: Word) {
        words.forEach {
            if(it.id == word.id) {
                it.word = word.word
                it.translate = word.translate
                it.like = word.like
            }
        }
        _wordsList.value = words
        isUpdate = true
    }

    fun insertWord(word: Word) {
        word.id = primaryKey++
        words.add(word)
        _wordsList.value = words
        isUpdate = true
        setPrimaryChange()
        // 只有插入单词才会发生主键改变
    }

    fun saveWords(state: Int) {
        // 如果发现保存不了，则改成即刻保存
        if(isUpdate == true) {
            if(((state == STOP) && (words.size < 50)) || (state == IMMI_SAVE) || ((state == PAUSE) && (words.size >= 50))) {
                // 只有onStop或者需要立即保存或者数据量过大才会保存
                viewModelScope.launch {
                    Repository.updateWordsListById(WordsList(bookId, words))
                    isUpdate = false
                }
            }
        }
    }

    fun savePrimaryKey() {
        // 只需要保存两个简单变量，不需要使用协程
        if(isSetPrimaryKeyChange == true) {
            Repository.savePrimaryKey(primaryKey)
            isSetPrimaryKeyChange = false
        }
        // 保存后即认为没有设置变化
    }

    fun setPrimaryChange() {
        // 设置变量发生变化
        if(isSetPrimaryKeyChange == false) {
            Repository.setChange()
            isSetPrimaryKeyChange = true
        }
    }

    fun refresh() {
        // 刷新自己
        _wordsList.value = _wordsList.value
    }

    suspend fun calculatePrimaryKey() : Long {
        // 无法从数据库读取正确的主键，只能强行计算
        var primaryKey = 0L
        return withContext(Dispatchers.IO) {
            val wordsLists = Repository.getAllWordsList()
            withContext(Dispatchers.Default) {
                for(wordsList in wordsLists) {
                    val maxId = wordsList.words.maxOfOrNull { it.id } ?: -1L
                    primaryKey = max(primaryKey, maxId)
                }
            }
            Repository.savePrimaryKey(primaryKey)
            primaryKey
        }
    }

}