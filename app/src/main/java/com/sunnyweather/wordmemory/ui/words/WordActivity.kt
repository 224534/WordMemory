package com.sunnyweather.wordmemory.ui.words

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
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
import com.sunnyweather.wordmemory.databinding.ActivityWordBinding
import com.sunnyweather.wordmemory.getResultLauncher
import com.sunnyweather.wordmemory.logic.model.Word
import com.sunnyweather.wordmemory.ui.ImportActivity
import kotlinx.coroutines.launch

class WordActivity : AppCompatActivity() {

    private val binding by lazy {
        ActivityWordBinding.inflate(layoutInflater)
    }
    private val viewModel by lazy {
        val bookId = intent.getLongExtra(IntentKeys.BOOK_ID, 0)
        val like = intent.getBooleanExtra(IntentKeys.LIKE, false)
        val bookName = intent.getStringExtra(IntentKeys.BOOK_NAME) ?: ""
        ViewModelProvider(this, WordViewModelFactory(bookId, bookName, like))[WordViewModel::class.java]
    }

    lateinit var setResultLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContentView(binding.root)
        // 记得更换activity视图为binding的根布局，否则显示的就与绑定的不是同一个

//        if(!viewModel.isInitialized) { //表示mainActivity是新建的，需要加载一些内容
//            viewModel.loadWords()
//            viewModel.isInitialized = true
//        }
        val layoutManager = LinearLayoutManager(this)
        binding.recyclerView.layoutManager = layoutManager
        val adapter = WordAdapter(
            onDeleteClick = { id -> onDeleteClick(id)},
            onLikeClick = { id, like -> onLikeClick(id, like)},
            onSetClick = { word -> onSetClick(word)}
        )
        binding.recyclerView.adapter = adapter

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // 只在start期间运行
                // 放在最前面，保证能够更快查询数据库
                viewModel.uiState.collect { state ->
                    adapter.submitList(state.words)
                }
            }
        }
//        viewModel.wordsList.observe(this) { value ->
//            if (viewModel.searchMessage.isEmpty()) {
//                adapter.submitList(value)
//                // 空搜索直接使用全部，注意需要创建新实例保证diffUtil能刷新
//            }
//            else {
//                adapter.submitList(value.filter {
//                    it.word.contains(viewModel.searchMessage) or it.translate.contains(viewModel.searchMessage)})
//                // 非空使用filter，这时候就是新实例，不需要额外toList
//            }
//        }

        setSupportActionBar(binding.toolBar)
        supportActionBar?.let {
            it.title = viewModel.bookName
            it.setDisplayHomeAsUpEnabled(true)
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
            val word = data.getStringExtra(IntentKeys.WORD)
            val translate = data.getStringExtra(IntentKeys.TRANSLATE)
            val like = data.getBooleanExtra(IntentKeys.LIKE, false)
            val id = data.getLongExtra(IntentKeys.WORD_ID, NodeIds.WORD_ID_NOT_SET)
            if(word != null && translate != null && id != NodeIds.WORD_ID_NOT_SET) {
                viewModel.updateWord(Word(id, viewModel.bookId, word, translate, like))
                // 这里需要id
            }
        }

        val addResultLauncher = getResultLauncher { data ->
            val word = data.getStringExtra(IntentKeys.WORD)
            val translate = data.getStringExtra(IntentKeys.TRANSLATE)
            val like = data.getBooleanExtra(IntentKeys.LIKE, false)
            if(word != null && translate != null) {
                viewModel.insertWord(word, translate, like)
                // 这里需要在viewModel中计算id，因此不用赋值
            }
        }

        val batchImportResultLauncher = getResultLauncher { data ->
            val input = data.getStringExtra(IntentKeys.IMPORT_TEXT)
            val deleteAll = data.getBooleanExtra(IntentKeys.DELETE_ALL, false)
            if(input != null) {
                val wordsList : MutableList<Word> = mutableListOf()
                val bookId = viewModel.bookId // 添加缓存
                // 按中文冒号分割
                if(input.length >= 6 && input.substring(0..5) == "114514") { //先读单词
                    val inputFinal = input.substring(6) //剪掉前面6个
                    val inputList = inputFinal.lines()
                    for (i in 0 until inputList.size step 2) {
                        wordsList.add(Word(0, bookId, inputList[i].trim(), inputList[i+1].trim(), viewModel.like))
                    }
                }
                else { //先读中文
                    val inputList = input.lines() //前面已经保证行数一定为偶数
                    for(i in 0 until inputList.size step 2) {
                        wordsList.add(Word(0, bookId, inputList[i+1].trim(), inputList[i].trim(), viewModel.like))
                        //奇数行为单词，偶数行为中文翻译，是否收藏与当前所处文件夹有关
                        //记得去掉空白符
                    }
                }
                if(deleteAll) viewModel.replaceWords(wordsList) // 要求删除则替换
                else viewModel.insertWordsList(wordsList) // 否则添加
            }
        }

        binding.addWord.setOnClickListener {
            val intent = Intent(this, WordDialogActivity::class.java)
            intent.putExtra(IntentKeys.LIKE, viewModel.like)
            addResultLauncher.launch(intent)
            //startActivityForResult(intent, 2)
        }

        if(viewModel.like) {
            // 收藏模式下导入会出问题，默认收藏模式不允许导入
            binding.batchImport.visibility = View.GONE
        }
        binding.batchImport.setOnClickListener {
            val intent = Intent(this, ImportActivity::class.java)
            val textNow = viewModel.getWords()
            val builder = StringBuilder()
            for (word in textNow) {
                builder.append(word.translate)
                builder.append("\n")
                builder.append(word.word)
                builder.append("\n")
            }
            intent.putExtra(IntentKeys.TEXT_NOW, builder.toString())
            batchImportResultLauncher.launch(intent)
        }

        binding.searchBtn.setOnClickListener {
            val search = binding.searchEdit.text.toString()
            viewModel.setSearchMsg(search)
        }

    }

    fun onDeleteClick(wordId: Long) {
        AlertDialog.Builder(this).apply {
            setMessage("删除这个单词？")
            setCancelable(true)
            setPositiveButton("确定") { _, _ ->
                viewModel.deleteWord(wordId)
            }
            setNegativeButton("取消") { _, _ -> }
            show()
        }
    }

    fun onLikeClick(id: Long, like: Boolean) {
        viewModel.setLike(id, like xor true)
        // 注意，这里传入的是当前like的状态，因此还需要反转
    }

    fun onSetClick(word: Word) {
        val intent = Intent(this, WordDialogActivity::class.java)
        intent.putExtra(IntentKeys.WORD_ID, word.id)
        intent.putExtra(IntentKeys.WORD, word.word)
        intent.putExtra(IntentKeys.LIKE, word.like)
        intent.putExtra(IntentKeys.TRANSLATE, word.translate)
        setResultLauncher.launch(intent)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when(item.itemId) {
            android.R.id.home -> {
                finish()
            }
        }
        return true
    }

}