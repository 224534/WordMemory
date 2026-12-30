package com.sunnyweather.wordmemory.ui.books

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.sunnyweather.wordmemory.IntentKeys
import com.sunnyweather.wordmemory.NodeIds
import com.sunnyweather.wordmemory.Toast
import com.sunnyweather.wordmemory.databinding.ActivityBookBinding
import com.sunnyweather.wordmemory.getResultLauncher
import com.sunnyweather.wordmemory.logic.model.Book
import com.sunnyweather.wordmemory.makeToast
import com.sunnyweather.wordmemory.ui.home.MainActivity
import com.sunnyweather.wordmemory.ui.words.WordActivity
import kotlinx.coroutines.launch

class BookActivity : AppCompatActivity() {

    private val binding by lazy {
        ActivityBookBinding.inflate(layoutInflater)
    }
    private val viewModel by lazy {
        val bookId = intent.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET)
        // 这个值必须传入，否则就要报错
        val name = intent.getStringExtra(IntentKeys.BOOK_NAME) ?: ""
        val like = intent.getBooleanExtra(IntentKeys.LIKE, false)
        ViewModelProvider(this, BookViewModelFactory(bookId, name, like))[BookViewModel::class.java]
    }

    lateinit var adapter: BookAdapter

    lateinit var setResultLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(binding.root)

        val layoutManager = LinearLayoutManager(this)
        binding.recyclerView.layoutManager = layoutManager
        adapter = BookAdapter(
            onDeleteClick = { bookId -> deleteBook(bookId) },
            onSetClick = { book -> setBook(book) },
            onOpenClick = { book -> openBook(book) },
            onItemClick = { book -> openItem(book) },
        )
        binding.recyclerView.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    adapter.submitList(state.books)
                }
            }
        }
//        if(!viewModel.isInitialized) {
//            viewModel.loadBooks() // 加载数据源
//            viewModel.isInitialized = true
//        }
//        viewModel.books.observe(this) { value ->
//            if(viewModel.searchMessage.isEmpty()) {
//                adapter.submitList(value.toList())
//            }
//            else {
//                adapter.submitList(value.filter {
//                    it.name.contains(viewModel.searchMessage)
//                })
//            }
//        }

        setSupportActionBar(binding.toolBar)
        supportActionBar?.let {
            it.setDisplayHomeAsUpEnabled(true)
            it.title = viewModel.name
        }
        val resourceId1 = resources.getIdentifier("status_bar_height", "dimen", "android")
        val resourceId2 = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val statusBarHeight = resources.getDimensionPixelSize(resourceId1)
        val navigationBarHeight = resources.getDimensionPixelSize(resourceId2)
        val layoutParams = binding.topMargin.layoutParams
        layoutParams.height = statusBarHeight - 20
        binding.topMargin.layoutParams = layoutParams
        val params = binding.bottomMargin.layoutParams
        params.height = navigationBarHeight
        binding.bottomMargin.layoutParams = params

        setResultLauncher = getResultLauncher { data ->
            // 修改book名字
            val bookName = data.getStringExtra(IntentKeys.BOOK_NAME)
            val bookId = data.getLongExtra(IntentKeys.BOOK_ID, NodeIds.BOOK_ID_NOT_SET)
            if(bookName != null) {
                viewModel.renameBookItem(bookId, bookName)
            }
        }

        val addResultLauncher = getResultLauncher { data ->
            // 新建目录项，需要显示说明是新建目录还是文件
            val name = data.getStringExtra(IntentKeys.BOOK_NAME) ?: ""
            val isFile = data.getBooleanExtra(IntentKeys.IS_FILE, false)
            if(name.isNotEmpty()) {
                viewModel.insertBookItem(name, isFile)
            }
        }
        binding.addBook.setOnClickListener {
            if(!viewModel.like) {
                val intent = Intent(this, BookDialogActivity::class.java)
                addResultLauncher.launch(intent)
                //startActivityForResult(intent, 2)
                //startActivity(intent)
            }
            else {
                "请前往单词本添加".makeToast(tag = Toast.TO_BOOK_ADD_TAG)
            }
        }

        binding.searchBtn.setOnClickListener {
            val search = binding.searchEdit.text.toString().trim()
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

    fun setBook(book: Book) {
        val intent = Intent(this, BookDialogActivity::class.java)
        intent.putExtra(IntentKeys.BOOK_NAME, book.name)
        intent.putExtra(IntentKeys.BOOK_ID, book.id)
        setResultLauncher.launch(intent)
        //更改数据在onResult部分
    }

    fun openBook(book: Book) {
        val intent = Intent(this, MainActivity::class.java)
        intent.putExtra(IntentKeys.BOOK_ID, book.id)
        intent.putExtra(IntentKeys.BOOK_NAME, book.name)
        intent.putExtra(IntentKeys.LIKE, viewModel.like)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK //清除所有其他页面
        startActivity(intent)
        finish()
    }

    fun openItem(book: Book) {
        val intent =
            if(book.isFile) Intent(this, WordActivity::class.java) // 文件直接跳转单次界面
            else Intent(this, BookActivity::class.java)
        intent.putExtra(IntentKeys.BOOK_ID, book.id)
        intent.putExtra(IntentKeys.BOOK_NAME, book.name)
        intent.putExtra(IntentKeys.LIKE, viewModel.like)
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
                val bookName = data.getStringExtra(IntentKeys.BOOK_NAME)
                val bookId = data.getLongExtra(IntentKeys.BOOK_ID, 0)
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