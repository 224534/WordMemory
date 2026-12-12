package com.sunnyweather.wordmemory.ui.person

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sunnyweather.wordmemory.logic.Repository
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.logic.model.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BookViewModel(
    val bookId: Long,
    val name: String,
    val likeOrNot: Boolean,
) : ViewModel() { // 单词本展示界面
    // 新版界面，全部的列表项都存在一个book中，成为一个字段。因此，所有文件名的修改，都需要全量修改整个book对象，原来的按照id单个修改需要全部废除。
    // 注意，对于新版目录实现，如果更新或删除目录，需要同时修改目录项与实际目录

    val books : LiveData<Book>
        get() = _books

    private val _books = MutableLiveData<Book>()
    private lateinit var booksValue : Book
    // 注意，这里的默认值只是随便输入的

    var isInitialized = false
    var searchMessage = ""

    fun loadBooks() { // 初始化加载数据
        if(_books.value == null) {
            viewModelScope.launch(Dispatchers.IO) {
                // 数据库自动分配IO线程，不需要切换
                booksValue = Repository.getBook(bookId)
                _books.postValue(booksValue)
            }
        }
    }

    suspend fun updateBooks() { // 更新livedata并完整存回数据库
        _books.postValue(booksValue)
        Repository.updateBookItem(booksValue)
    }

    fun insertBookItem(name: String, isFile: Boolean) { // 在当前目录中增加一个目录项
        viewModelScope.launch(Dispatchers.IO) {
            val newBookId = Repository.insertBookItem(name, isFile)
            // 为目录项新建数据库项
            booksValue.filesList.add(File(newBookId, name, isFile))
            updateBooks()
        }
    }

    fun updateBookItem(bookId: Long, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val index = booksValue.filesList.indexOfFirst { it.id == bookId }
            if(index != -1) {
                booksValue.filesList[index].name = name // 修改目录项
                updateBooks() // 更新当前目录
                Repository.updateBookNameById(bookId, name) // 修改实际目录或文件
            }
        }
    }

    fun deleteBookItem(bookId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            booksValue.filesList.removeAll { it.id == bookId }
            updateBooks() // 更新当前目录
            Repository.deleteBookItemById(bookId)
        }
    }

//    fun insertBookItem(bookName: String) {
//        viewModelScope.launch(Dispatchers.IO) {
//            // 数据库自动分配IO线程，不需要切换
//            Repository.insertBookItem(bookName)
//            // 虽然是挂起函数，但是没有异步执行的逻辑，在同一个协程作用域中仍然会顺序执行
//            booksValue = Repository.getBookItem()
//            _books.postValue(booksValue)
//        }
//    }
//
//    fun updateBookNameById(bookId: Long, name: String) {
//        viewModelScope.launch(Dispatchers.IO) {
//            // 先更新ui，防止界面更新延迟
//            val index = booksValue.booksList.indexOfFirst { it.id == bookId }
//            if(index != -1) {
//                booksValue.booksList[index].name = name
//                _books.postValue(booksValue)
//            }
//            // 最后更新数据库
//            Repository.updateBookNameById(bookId, name)
//        }
//    }
//
//    fun deleteBookItem(book: Book) {
//        viewModelScope.launch(Dispatchers.IO) {
//            // 先更新ui，防止界面更新延迟
//            booksValue.booksList.removeAll { it.id == book.id }
//            _books.postValue(booksValue)
//            // 最后更新数据库
//            Repository.deleteBookItem(book)
//        }
//    }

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