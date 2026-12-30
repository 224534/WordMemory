package com.sunnyweather.wordmemory.ui.words

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Word
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WordUiState(
    val allWords : List<Word> = emptyList(),
    val words : List<Word> = emptyList(),
)
class WordViewModel(
    val bookId: Long,
    val bookName: String,
    val like: Boolean
) : ViewModel() {
    // word页面从单词本中进来，则一定找得到book的id，不可能为空

//    var isInitialized = false
//    var searchMessage = ""
//    // 用于保存搜索的关键词
//
//    val wordsList : LiveData<MutableList<Word>>
//        get() = _wordsList
//
//    private var _wordsList = MutableLiveData<MutableList<Word>>() //因为所有数据都是先改book的value然后上传数据库，因此value一定不会落后
//
//    private val words = mutableListOf<Word>()
//    // 收藏的筛选在load中实现，后续不需要筛选收藏

    private val searchMessage = MutableStateFlow("")

    // Room 观察流：数据库发生变化时自动重新发射
    private val sourceWords = Repository.observeWords(bookId, like)

    val uiState: StateFlow<WordUiState> = combine(sourceWords, searchMessage) { words, searchMessage ->
        // 在搜索信息的流发射时，单词本的流并不会变动，因此只会执行filter，不会重查数据库
        val visibleWords = if (searchMessage.isBlank()) {
            words
        } else {
            words.filter {
                it.word.contains(searchMessage, ignoreCase = true) || it.translate.contains(searchMessage, ignoreCase = true)
            }
        }
        WordUiState(words, visibleWords)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = WordUiState()
    )
    // flow：冷流，可以理解为工作流，只有在下游collect订阅时才会发射值。但是内部可以通过观察者模式实现无限循环以及挂起直到内容更新时自动发射。从而实现类似热流的效果，但是没有订阅就不会发射。
    // stateFlow：热流，使用观察者模式与挂起函数，在上游发射时，会通过观察者模式激活挂起函数，并执行通知所有订阅者的行为。
    // combine函数：聚合流的流，可以收集流，并设置一个转换函数，将上游流发射的值转换后，发射给下游订阅者。默认是冷流，只有在下游用户collect的时候才会从上游获取值并转换
    // stateIn函数：将冷流转化成热流，可以设置一个协程scope管理生命周期，相当于自己实现了观察者模式与挂起函数，用于将冷流转化成热流。start可以设置这个热流启动的时间，可以在协程生命周期启动时，或者首次订阅时启动。initialValue用于设置初始值。

//    fun loadWords() {
//        // 初始加载，只在一开始生效
//        if(_wordsList.value == null) {
//            viewModelScope.launch(Dispatchers.IO) {
//                words.addAll(Repository.getWords(bookId, like))
//                refreshIO()
//            }
//        }
//    }

//    suspend fun reloadWords() {
//        words.clear()
//        words.addAll(Repository.getWords(bookId, like))
//        refreshIO()
//    }

    fun getWords() = uiState.value.allWords
    // 必须返回全量完整的单词，以保证批量修改能够进行

    fun deleteWord(id: Long) {
        viewModelScope.launch {
            Repository.deleteWord(id)
        }
    }

    fun updateWord(word: Word) {
        viewModelScope.launch {
            Repository.updateWord(word)
        }
    }

    fun setLike(id: Long, like: Boolean) {
        viewModelScope.launch {
            Repository.setLike(id, like)
        }
    }

    fun insertWord(word: String, translate: String, like: Boolean) {
        viewModelScope.launch {
            Repository.insertWord(Word(0, bookId, word, translate, like))
        }
    }

    fun insertWordsList(wordsList: List<Word>) {
        viewModelScope.launch {
            Repository.insertWordsList(wordsList)
        }
    }

    fun replaceWords(wordsList: List<Word>) {
        viewModelScope.launch {
            Repository.replaceWords(bookId, wordsList)
        }
    }

    fun setSearchMsg(search: String) {
        // 用于设置搜索的信息，并且刷新
        searchMessage.value = search
    }

//    fun deleteWord(id: Long) {
//        viewModelScope.launch(Dispatchers.IO) {
//            words.removeIf { it.id == id }
//            refreshIO()
//            Repository.deleteWord(id)
//        }
//    }
//
//    fun updateWord(word: Word) {
//        viewModelScope.launch(Dispatchers.IO) {
//            val index = words.indexOfFirst { it.id == word.id }
//            if(index == -1) return@launch
//            words[index] = words[index].copy(
//                word = word.word,
//                translate = word.translate
//            )
//            refreshIO()
//            Repository.updateWord(word)
//        }
//    }
//
//    fun setLike(id: Long, like: Boolean) {
//        viewModelScope.launch(Dispatchers.IO) {
//            val index = words.indexOfFirst { it.id == id }
//            if(index == -1) return@launch
//            words[index] = words[index].copy(
//                like = like
//            )
//            refreshIO()
//            Repository.setLike(id, like)
//        }
//    }
//
//    fun insertWord(word: String, translate: String, like: Boolean) {
//        viewModelScope.launch(Dispatchers.IO) {
//            val newWordId = Repository.insertWord(Word(0, bookId, word, translate, like))
//            val newWord = Word(newWordId, bookId, word, translate, like)
//            words.add(newWord)
//            refreshIO()
//        }
//    }
//
//    fun replaceWords(wordsList: MutableList<Word>) {
//        viewModelScope.launch(Dispatchers.IO) {
//            Repository.deleteByOwner(bookId)
//            Repository.insertWordsList(wordsList)
//            reloadWords() // 涉及批量修改必须重新加载全部
//        }
//    }
//
//    fun insertWordsList(wordsList: MutableList<Word>) {
//        viewModelScope.launch(Dispatchers.IO) {
//            Repository.insertWordsList(wordsList)
//            reloadWords() // 直接重新加载，免得还要生成一个数组加入
//        }
//    }
//
//    fun setSearchMsg(search: String) {
//        // 用于设置搜索的信息，并且刷新
//        searchMessage = search
//        refresh()
//    }
//
//    fun refresh() {
//        // 刷新自己
//        _wordsList.value = words
//    }
//
//    fun refreshIO() {
//        // 在IO线程刷新
//        _wordsList.postValue(words)
//    }

}