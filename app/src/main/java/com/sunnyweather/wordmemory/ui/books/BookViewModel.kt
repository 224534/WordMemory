package com.sunnyweather.wordmemory.ui.books

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Book
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BookUiState(
    val books: List<Book> = emptyList(),
    // 因为book不需要批量导入与修改，因此只需要保留一份筛选后的即可
)

class BookViewModel(
    val parentId: Long,
    val name: String,
    val like: Boolean,
) : ViewModel() { // 单词本展示界面
    // 新版界面，全部的列表项都存在一个book中，成为一个字段。因此，所有文件名的修改，都需要全量修改整个book对象，原来的按照id单个修改需要全部废除。
    // 注意，对于新版目录实现，如果更新或删除目录，需要同时修改目录项与实际目录

//    val books : LiveData<MutableList<Book>>
//        get() = _books
//    private val _books = MutableLiveData<MutableList<Book>>()
//    private val booksList = mutableListOf<Book>()
//    var isInitialized = false
//    var searchMessage = ""

    val searchMessage = MutableStateFlow("")

    val sourceBooks = Repository.observeBooksFromDir(parentId)
    // Room 数据库冷流

    val uiState: StateFlow<BookUiState> = combine(sourceBooks, searchMessage) { books, searchMessage ->
        val visibleBooks = if(searchMessage.isBlank()) {
            books
        }
        else books.filter { it.name.contains(searchMessage, ignoreCase = true) }
        BookUiState(visibleBooks)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BookUiState()
    )

//    fun loadBooks() { // 初始化加载数据
//        if(_books.value == null) {
//            viewModelScope.launch(Dispatchers.IO) {
//                // 数据库自动分配IO线程，不需要切换
//                booksList.addAll(Repository.getBooksFromDir(parentId))
//                refreshIO()
//            }
//        }
//    }

    fun insertBookItem(name: String, isFile: Boolean) { // 在当前目录中增加一个目录项
        viewModelScope.launch {
            // 注意必须填id = 0，否则数据库不会触发自增
            Repository.insertBook(Book(0, parentId, name, isFile))
        }
    }

    fun renameBookItem(id: Long, name: String) {
        viewModelScope.launch {
            Repository.renameBook(id, name) // 修改实际目录或文件
        }
    }

    fun deleteBookItem(id: Long) {
        viewModelScope.launch {
            Repository.deleteBook(id)
        }
    }

    fun setSearchMsg(search: String) {
        // 用于设置搜索的信息，并且刷新
        searchMessage.value = search
    }

//    fun loadBooks() { // 初始化加载数据
//        if(_books.value == null) {
//            viewModelScope.launch(Dispatchers.IO) {
//                // 数据库自动分配IO线程，不需要切换
//                booksList.addAll(Repository.getBooksFromDir(parentId))
//                refreshIO()
//            }
//        }
//    }
//
//    fun insertBookItem(name: String, isFile: Boolean) { // 在当前目录中增加一个目录项
//        viewModelScope.launch(Dispatchers.IO) {
//            // 注意必须填id = 0，否则数据库不会触发自增
//            val newBookId = Repository.insertBook(Book(0, parentId, name, isFile))
//            // 为目录项新建数据库项
//            val newBook = Book(newBookId, parentId, name, isFile)
//            booksList.add(newBook)
//            refreshIO()
//        }
//    }
//
//    fun renameBookItem(id: Long, name: String) {
//        viewModelScope.launch(Dispatchers.IO) {
//            val index = booksList.indexOfFirst { it.id == id }
//            if(index != -1) {
//                booksList[index] = booksList[index].copy(
//                    name = name
//                )
//                refreshIO()
//                Repository.renameBook(id, name) // 修改实际目录或文件
//            }
//        }
//    }
//
//    fun deleteBookItem(id: Long) {
//        viewModelScope.launch(Dispatchers.IO) {
//            booksList.removeAll { it.id == id }
//            refreshIO()
//            Repository.deleteBook(id)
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
//        // 由于只对外展示livedata数据，而能够自由改变的mutableLivedata不对外展示，因此_books的值不会自由改变，更新直接赋原值即可
//        _books.value = booksList
//    }
//
//    fun refreshIO() {
//        _books.postValue(booksList)
//    }

}