package com.sunnyweather.wordmemory.ui.person

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.MenuItem
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.MyApplication
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.getResultLauncher
import com.sunnyweather.wordmemory.logic.model.File
import com.sunnyweather.wordmemory.makeToast
import com.sunnyweather.wordmemory.ui.home.MainActivity

class BookActivity : AppCompatActivity() {

    class BookViewmodelFactory(
        private val bookId: Long,
        private val name: String,
        private val likeOrNot: Boolean,
        ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BookViewModel(bookId, name, likeOrNot) as T
        }
    }

    val viewModel by lazy {
        val bookId = intent.getLongExtra("book_id", -1)
        // 这个值必须传入，否则就要报错
        val name = intent.getStringExtra("book_name") ?: ""
        val likeOrNot = intent.getBooleanExtra("like_or_not", false)
        ViewModelProvider(this, BookViewmodelFactory(bookId, name, likeOrNot))[BookViewModel::class.java]
    }

    lateinit var adapter: BookAdapter

    lateinit var setResultLauncher: ActivityResultLauncher<Intent>

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_book)
        val recyclerView = findViewById<RecyclerView>(R.id.BookRecyclerView)
        val toolBar = findViewById<Toolbar>(R.id.BookToolBar)
        val addBook = findViewById<Button>(R.id.addBook)
        val searchEdit = findViewById<EditText>(R.id.searchEdit)
        val searchBtn = findViewById<Button>(R.id.search)
        val topMargin = findViewById<ImageView>(R.id.topMargin)
        val bottomMargin =  findViewById<ImageView>(R.id.bottomMargin)

        val layoutManager = LinearLayoutManager(this)
        recyclerView.layoutManager = layoutManager
        adapter = BookAdapter(
            onDeleteClick = { bookId -> deleteBook(bookId) },
            onSetClick = { book -> setBook(book) },
            onOpenClick = { book -> openBook(book) },
            onItemClick = { book -> openItem(book) },
        )
        recyclerView.adapter = adapter

        if(!viewModel.isInitialized) {
            viewModel.loadBooks() // 加载数据源
            viewModel.isInitialized = true
        }
        viewModel.books.observe(this) { books ->
            adapter.updateBooks(books.filesList, viewModel.searchMessage)
        }

        setSupportActionBar(toolBar)
        supportActionBar?.let {
            it.setDisplayHomeAsUpEnabled(true)
            if(!viewModel.likeOrNot)
                it.title = "我的单词本"
            else it.title = "我的收藏"
        }
        val resourceId1 = resources.getIdentifier("status_bar_height", "dimen", "android")
        val resourceId2 = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val statusBarHeight = resources.getDimensionPixelSize(resourceId1)
        val navigationBarHeight = resources.getDimensionPixelSize(resourceId2)
        val layoutParams = topMargin.layoutParams
        layoutParams.height = statusBarHeight - 20
        topMargin.layoutParams = layoutParams
        val params = bottomMargin.layoutParams
        params.height = navigationBarHeight
        bottomMargin.layoutParams = params

        setResultLauncher = getResultLauncher { data ->
            // 修改book名字
            val bookName = data.getStringExtra("book_name")
            val bookId = data.getLongExtra("book_id", 0)
            if(bookName != null) {
                viewModel.updateBookItem(bookId, bookName)
            }
        }

        val addResultLauncher = getResultLauncher { data ->
            // 新建目录项，需要显示说明是新建目录还是文件
            val name = data.getStringExtra("book_name") ?: ""
            val isFile = data.getBooleanExtra("is_file", false)
            if(name.isNotEmpty()) {
                viewModel.insertBookItem(name, isFile)
            }
        }
        addBook.setOnClickListener {
            if(!viewModel.likeOrNot) {
                val intent = Intent(this, BookDialogActivity::class.java)
                addResultLauncher.launch(intent)
                //startActivityForResult(intent, 2)
                //startActivity(intent)
            }
            else {
                "请前往单词本添加".makeToast(tag = MyApplication.TO_BOOK_ADD_TAG)
            }
        }

        searchBtn.setOnClickListener {
            val search = searchEdit.text.toString().trim()
            viewModel.setSearchMsg(search)
        }

    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            android.R.id.home -> {
                finish()
            }
        }
        return true
    }

    fun deleteBook(bookId: Long) {
        AlertDialog.Builder(this).apply {
            setMessage("删除这个文件？")
            setCancelable(true)
            setPositiveButton("确定") { _, _ ->
                viewModel.deleteBookItem(bookId)
            }
            setNegativeButton("取消") { _, _ -> }
            show()
        }
    }

    fun setBook(file: File) {
        val intent = Intent(this, BookDialogActivity::class.java)
        intent.putExtra("book_name", file.name)
        intent.putExtra("book_id", file.id)
        setResultLauncher.launch(intent)
        //更改数据在onResult部分
    }

    fun openBook(file: File) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra("book_id", file.id)
        intent.putExtra("book_name", file.name)
        intent.putExtra("like_or_not", viewModel.likeOrNot)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK //清除所有其他页面
        startActivity(intent)
        finish()
    }

    fun openItem(file: File) {
        val intent =
            if(file.isFile) Intent(this, WordActivity::class.java) // 文件直接跳转单次界面
            else Intent(this, BookActivity::class.java)
        intent.putExtra("book_id", file.id)
        intent.putExtra("book_name", file.name)
        intent.putExtra("like_or_not", viewModel.likeOrNot)
        startActivity(intent)
    }

    /*override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        caller: ComponentCaller
    ) {
        super.onActivityResult(requestCode, resultCode, data, caller)
        when(requestCode) {
            1 -> if(resultCode == RESULT_OK && data != null) {
                val bookName = data.getStringExtra("book_name")
                val bookId = data.getLongExtra("book_id", 0)
                val book = viewModel.getBookById(bookId)
                if(bookName != null) {
                    book.name = bookName
                    viewModel.updateBookItem(book)
                    recreate()
                }
            }
            2 -> if(resultCode == RESULT_OK && data != null) recreate()
        }
    }*/

}