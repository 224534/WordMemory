package com.sunnyweather.wordmemory.ui.person

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.WordPrefer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BookViewModel : ViewModel() {

    val books : LiveData<MutableList<WordPrefer>>
        get() = _books

    private val _books = MutableLiveData<MutableList<WordPrefer>>()

    var isInitialized = false
    var likeOrNot = false

    fun loadBooks() { // 初始化加载数据
        if(_books.value == null) {
            viewModelScope.launch(Dispatchers.IO) {
                _books.postValue(Repository.getBooksNames())
            }
        }
    }

    fun updateBookNameById(bookId: Long, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // 先更新ui，防止界面更新延迟
            val curBooks = _books.value?.toMutableList() ?: mutableListOf()
            // 防止为空的获取方法
            val index = curBooks.indexOfFirst { it.id == bookId }
            if(index != -1) {
                curBooks[index].name = name
                _books.postValue(curBooks)
            }
            // 最后更新数据库
            Repository.updateBookNameById(bookId, name)
        }
    }

    fun deleteBookItem(book: WordPrefer) {
        viewModelScope.launch(Dispatchers.IO) {
            // 先更新ui，防止界面更新延迟
            val curBooks = _books.value?.toMutableList() ?: mutableListOf()
            curBooks.removeAll { it.id == book.id }
            _books.postValue(curBooks)
            // 最后更新数据库
            Repository.deleteBookItem(book)
        }
    }

//    fun getBookById(id : Long) = Repository.getBookById(id)

    fun refresh() {
        // 由于只对外展示livedata数据，而能够自由改变的mutableLivedata不对外展示，因此_books的值不会自由改变，更新直接赋原值即可
        _books.value = _books.value
    }

    /*fun getBooks() : List<WordPrefer>{
        val books = Repository.getBooks()
        Log.d("BookViewModel", "$books")
        return books
    }*/

    //    fun getBooks() : MutableList<WordPrefer> { //每次修改数据库时，book都会同步更新，直接返回即可
//        if(_books.value == null) _books.value = Repository.getBooks()
//        return _books.value!! //数据库中不可能空
//    }

//    fun updateBookItem(book: WordPrefer) {
//        viewModelScope.launch(Dispatchers.IO) {
//            // 先更新ui，防止界面更新延迟
//            val curBooks = _books.value?.toMutableList() ?: mutableListOf()
//            // 防止为空的获取方法
//            val index = curBooks.indexOfFirst { it.id == book.id }
//            if(index != -1) {
//                curBooks[index] = book
//                _books.postValue(curBooks)
//            }
//            // 最后更新数据库
//            Repository.updateBookItem(book)
//        }
//        // 注：这种方案中，使用postvalue可能会出问题，应注意观察
//    }

}