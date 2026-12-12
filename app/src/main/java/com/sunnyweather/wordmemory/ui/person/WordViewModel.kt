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

class WordViewModel(
    val bookId: Long,
    val bookName: String,
    val likeOrNot: Boolean
) : ViewModel() {
    // word页面从单词本中进来，则一定找得到book的id，不可能为空
    // 同时，word页面并没有放置修改bookName的组件，因此，在所有与word有关的类中，只需要使用WordsList，不需要使用WordPrefer

    var primaryKey = -1L
    // 上面的需要在初始建立时赋值

    var isInitialized = false
    private var isUpdate = false
    private var isSetPrimaryKeyChange = false
    var searchMessage = ""
    // 用于保存搜索的关键词

    companion object {
        const val IMMI_SAVE = 0
        const val PAUSE = 1
        const val STOP = 2
    }

    val wordsList : LiveData<MutableList<Word>>
        get() = _wordsList

    private var _wordsList = MutableLiveData<MutableList<Word>>() //因为所有数据都是先改book的value然后上传数据库，因此value一定不会落后
    private var words = mutableListOf<Word>() // 缓存一份

    fun loadWords() {
        if(_wordsList.value == null) {
            viewModelScope.launch {
                words = Repository.getWordsListById(bookId).words
                _wordsList.value = words
            }
        }
    }

    fun loadPrimaryKey() {
        // 打开IO线程加载
        viewModelScope.launch(Dispatchers.IO) {
            primaryKey = Repository.loadPrimaryKey()
            calculatePrimaryKey()
            if(primaryKey == -1L) {
                Log.d("WordViewModel", "主键发生错误，需要重新计算")
                // 主键为-1表示无法正确加载，必须全部重新计算
                primaryKey = calculatePrimaryKey()
                // 注意，此处已经在IO线程中
            }
        }
    }

    fun getWords() = words.toMutableList()
    // 所有wordsList的改变都要通过words，因此直接返回words的复制品即可
    // 不能直接返回，否则又会联动改变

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

    fun insertWordsList(wordsList: MutableList<Word>) {
        wordsList.forEach {
            it.id = primaryKey++
            words.add(it)
        }
        _wordsList.value = words
        isUpdate = true
        setPrimaryChange()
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

    fun setSearchMsg(search: String) {
        // 用于设置搜索的信息，并且刷新
        searchMessage = search
        refresh()
    }

    fun refresh() {
        // 刷新自己
        _wordsList.value = _wordsList.value
    }

    suspend fun calculatePrimaryKey() : Long {
        // 无法从数据库读取正确的主键，只能强行计算
        // 在打开前已经在IO线程中，不需要切换
        val wordsLists = Repository.getAllWordsList()
        val maxId = withContext(Dispatchers.Default) {
            // 先将所有列表展平成一个，然后选择最大值
            wordsLists.flatMap { it.words }.maxOfOrNull { it.id } ?: -1L
        }
        val primaryKey = max(maxId, 1L)
        Repository.savePrimaryKey(primaryKey)
        return primaryKey
    }

    /*fun testTime() {
        val testTime = 10
        viewModelScope.launch(Dispatchers.IO) {
            var timeSum = 0L
            repeat(testTime) {
                timeSum += calculatePrimaryKeyTimeTest()
            }
            Log.d("TimeTest", "平均用时${timeSum / testTime}")
        }
    }

    suspend fun calculatePrimaryKeyTimeTest(): Long {
        val wordsLists = createTestData(20000)
        val batteryManager = MyApplication.context.getSystemService(BatteryManager::class.java)
        val start = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)

        val time = measureTimeMillis {
//            val maxId = withContext(Dispatchers.Default) {
//                // 先将所有列表展平成一个，然后选择最大值
//                wordsLists.flatMap { it.words }.maxOfOrNull { it.id } ?: -1L
//            }
            val maxId = wordsLists.flatMap { it.words }.maxOfOrNull { it.id } ?: -1L
            val primaryKey = max(maxId, 1L)
            Repository.savePrimaryKey(primaryKey)
        }

        val end = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val consumption = start - end // 微安时(μAh)
        Log.d("TimeTest", "运行时间为$time，消耗电量${consumption}μAh")
        return time
    }

    fun createTestData(testSize: Int): List<WordsList> {
        val testList = mutableListOf<WordsList>()
        val testWordList = mutableListOf<Word>()
        repeat(testSize / 50) { // 假设一个单词本有50个单词
            for(i in 1 .. 50) {
                testWordList.add(Word("", "", false, i.toLong()))
                // 构造的id为i自增
            }
            testList.add(WordsList(1L, testWordList))
        }
        return testList
    }*/

}