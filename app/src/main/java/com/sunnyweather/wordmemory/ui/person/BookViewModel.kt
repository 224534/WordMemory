package com.sunnyweather.wordmemory.ui.person

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BookViewModel : ViewModel() {

    val books : LiveData<MutableList<Book>>
        get() = _books

    private val _books = MutableLiveData<MutableList<Book>>()
    private var booksValue = mutableListOf<Book>()

    var isInitialized = false
    var likeOrNot = false
    var searchMessage = ""

    fun loadBooks() { // 初始化加载数据
        if(_books.value == null) {
            viewModelScope.launch {
                // 数据库自动分配IO线程，不需要切换
                booksValue = Repository.getBooksNames()
                _books.value = booksValue
            }
        }
    }

    fun insertBookItem(bookName: String) {
        viewModelScope.launch {
            // 数据库自动分配IO线程，不需要切换
            Repository.insertBookItem(bookName)
            // 虽然是挂起函数，但是没有异步执行的逻辑，在同一个协程作用域中仍然会顺序执行
            booksValue = Repository.getBooksNames()
            _books.value = booksValue
        }
    }

    fun updateBookNameById(bookId: Long, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // 先更新ui，防止界面更新延迟
            val index = booksValue.indexOfFirst { it.id == bookId }
            if(index != -1) {
                booksValue[index].name = name
                _books.postValue(booksValue)
            }
            // 最后更新数据库
            Repository.updateBookNameById(bookId, name)
        }
    }

    fun deleteBookItem(book: Book) {
        viewModelScope.launch(Dispatchers.IO) {
            // 先更新ui，防止界面更新延迟
            booksValue.removeAll { it.id == book.id }
            _books.postValue(booksValue)
            // 最后更新数据库
            Repository.deleteBookItem(book)
        }
    }

    fun setSearchMsg(search: String) {
        // 用于设置搜索的信息，并且刷新
        searchMessage = search
        refresh()
    }

    fun refresh() {
        // 由于只对外展示livedata数据，而能够自由改变的mutableLivedata不对外展示，因此_books的值不会自由改变，更新直接赋原值即可
        _books.value = _books.value
    }

}