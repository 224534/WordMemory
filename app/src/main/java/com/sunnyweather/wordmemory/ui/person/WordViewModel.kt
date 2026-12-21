package com.sunnyweather.wordmemory.ui.person

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WordViewModel(
    val bookId: Long,
    val bookName: String,
    val like: Boolean
) : ViewModel() {
    // word页面从单词本中进来，则一定找得到book的id，不可能为空

    var isInitialized = false
    var searchMessage = ""
    // 用于保存搜索的关键词

    val wordsList : LiveData<MutableList<Word>>
        get() = _wordsList

    private var _wordsList = MutableLiveData<MutableList<Word>>() //因为所有数据都是先改book的value然后上传数据库，因此value一定不会落后

    private val words = mutableListOf<Word>()
    // 收藏的筛选在load中实现，后续不需要筛选收藏

    fun loadWords() {
        // 初始加载，只在一开始生效
        if(_wordsList.value == null) {
            viewModelScope.launch(Dispatchers.IO) {
                words.addAll(Repository.getWords(bookId, like))
                refreshIO()
            }
        }
    }

    suspend fun reloadWords() {
        words.clear()
        words.addAll(Repository.getWords(bookId, like))
        refreshIO()
    }

    fun getWords() = words.toMutableList()
    // 所有wordsList的改变都要通过words，因此直接返回words的复制品即可
    // 不能直接返回，否则又会联动改变

    fun deleteWord(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            words.removeIf { it.id == id }
            refreshIO()
            Repository.deleteWord(id)
        }
    }

    fun updateWord(word: Word) {
        viewModelScope.launch(Dispatchers.IO) {
            words.forEach {
                if(it.id == word.id) {
                    // 另外两个id属于不可变量，不需要改
                    it.word = word.word
                    it.translate = word.translate
                    it.isLiked = word.isLiked
                }
            }
            refreshIO()
            Repository.updateWord(word)
        }
    }

    fun setLike(id: Long, isLiked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            words.forEach {
                if(it.id == id) {
                    it.isLiked = isLiked
                }
            }
            refreshIO()
            Repository.setLike(id, isLiked)
        }
    }

    fun insertWord(word: String, translate: String, isLiked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val newWordId = Repository.insertWord(Word(0, bookId, word, translate, isLiked))
            val newWord = Word(newWordId, bookId, word, translate, isLiked)
            words.add(newWord)
            refreshIO()
        }
    }

    fun replaceWords(wordsList: MutableList<Word>) {
        viewModelScope.launch(Dispatchers.IO) {
            Repository.deleteByOwner(bookId)
            Repository.insertWordsList(wordsList)
            reloadWords() // 涉及批量修改必须重新加载全部
        }
    }

    fun insertWordsList(wordsList: MutableList<Word>) {
        viewModelScope.launch(Dispatchers.IO) {
            Repository.insertWordsList(wordsList)
            reloadWords() // 直接重新加载，免得还要生成一个数组加入
        }
    }

    fun setSearchMsg(search: String) {
        // 用于设置搜索的信息，并且刷新
        searchMessage = search
        refresh()
    }

    fun refresh() {
        // 刷新自己
        _wordsList.value = words
    }

    fun refreshIO() {
        // 在IO线程刷新
        _wordsList.postValue(words)
    }

}