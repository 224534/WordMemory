package com.sunnyweather.wordmemory.ui.person

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sunnyweather.wordmemory.R
import com.sunnyweather.wordmemory.getResultLauncher
import com.sunnyweather.wordmemory.logic.model.Word

class WordActivity : AppCompatActivity() {

    val viewModel by lazy {
        val bookId = intent.getLongExtra("book_id", 0)
        val likeOrNot = intent.getBooleanExtra("like_or_not", false)
        val bookName = intent.getStringExtra("book_name") ?: ""
        ViewModelProvider(this, WordViewModelFactory(bookId, bookName, likeOrNot))[WordViewModel::class.java]
    }

    lateinit var setResultLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_word)
        val toolBar = findViewById<androidx.appcompat.widget.Toolbar>(R.id.WordToolBar)
        val recyclerView = findViewById<RecyclerView>(R.id.WordRecyclerView)
        val addWord = findViewById<Button>(R.id.addWord)
        val batchImport = findViewById<Button>(R.id.batchImport)
        val searchEdit = findViewById<EditText>(R.id.searchEdit)
        val searchBtn = findViewById<Button>(R.id.search)
        val topMargin = findViewById<ImageView>(R.id.topMargin)
        val bottomMargin =  findViewById<ImageView>(R.id.bottomMargin)


        if(!viewModel.isInitialized) { //表示mainActivity是新建的，需要加载一些内容
            viewModel.loadWords()
            viewModel.loadPrimaryKey()
            viewModel.isInitialized = true
        }

        setSupportActionBar(toolBar)
        supportActionBar?.let {
            it.title = viewModel.bookName
            it.setDisplayHomeAsUpEnabled(true)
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

        val layoutManager = LinearLayoutManager(this)
        recyclerView.layoutManager = layoutManager
        val adapter = WordAdapter(
            likeOrNot = viewModel.likeOrNot,
            onDeleteClick = { wordId -> onDeleteClick(wordId)},
            onLikeClick = { word -> onLikeClick(word)},
            onSetClick = { word -> onSetClick(word)}
        )
        recyclerView.adapter = adapter

        viewModel.wordsList.observe(this) { value ->
            adapter.updateWords(value, viewModel.searchMessage)
        }

        setResultLauncher = getResultLauncher { data ->
            val word = data.getStringExtra("word")
            val translate = data.getStringExtra("translate")
            val like = data.getBooleanExtra("like_or_not", false)
            val id = data.getLongExtra("id", -1L)
            if(word != null && translate != null && id != -1L) {
                viewModel.updateWord(Word(word, translate, like, id))
                // 这里需要id
            }
        }

        val addResultLauncher = getResultLauncher { data ->
            val word = data.getStringExtra("word")
            val translate = data.getStringExtra("translate")
            val like = data.getBooleanExtra("like_or_not", false)
            if(word != null && translate != null) {
                viewModel.insertWord(Word(word, translate, like))
                // 这里需要在viewModel中计算id，因此不用赋值
            }
        }

        val batchImportResultLauncher = getResultLauncher { data ->
            val input = data.getStringExtra("import_text")
            val deleteAll = data.getBooleanExtra("delete_all", false)
            if(deleteAll) {
                viewModel.deleteAllWords() //删除原来全部数据
            }
            if(input != null) {
                val wordsList : MutableList<Word> = mutableListOf()
                // 按中文冒号分割
                if(input.length >= 6 && input.substring(0..5) == "114514") { //先读单词
                    val inputFinal = input.substring(6) //剪掉前面6个
                    val inputList = inputFinal.lines()
                    for (i in 0 until inputList.size step 2) {
                        wordsList.add(Word(inputList[i].trim(), inputList[i+1].trim(), viewModel.likeOrNot))
                    }
                }
                else { //先读中文
                    val inputList = input.lines() //前面已经保证行数一定为偶数
                    for(i in 0 until inputList.size step 2) {
                        wordsList.add(Word(inputList[i+1].trim(), inputList[i].trim(), viewModel.likeOrNot))
                        //奇数行为单词，偶数行为中文翻译，是否收藏与当前所处文件夹有关
                        //记得去掉空白符
                    }
                }
                viewModel.insertWordsList(wordsList)
                viewModel.saveWords(WordViewModel.IMMI_SAVE) // 修改数量多，立即保存
            }
        }
        addWord.setOnClickListener {
            val intent = Intent(this, WordDialogActivity::class.java)
            intent.putExtra("like_or_not", viewModel.likeOrNot)
            addResultLauncher.launch(intent)
            //startActivityForResult(intent, 2)
        }

        batchImport.setOnClickListener {
            val intent = Intent(this, ImportActivity::class.java)
            val textNow = if(!viewModel.likeOrNot) viewModel.getWords()
                        else viewModel.getWords().filter { it.like }
            val builder = StringBuilder()
            for (word in textNow) {
                builder.append(word.translate)
                builder.append("\n")
                builder.append(word.word)
                builder.append("\n")
            }
            intent.putExtra("text_now", builder.toString())
            batchImportResultLauncher.launch(intent)
        }

        searchBtn.setOnClickListener {
            val search = searchEdit.text.toString()
            viewModel.setSearchMsg(search)
        }

    }

    fun onDeleteClick(wordId: Long) {
        AlertDialog.Builder(this).apply {
            setMessage("删除这个单词？")
            setCancelable(true)
            setPositiveButton("确定") { dialog, which ->
                viewModel.deleteWord(wordId)
            }
            setNegativeButton("取消") { dialog, which -> }
            show()
        }
    }

    fun onLikeClick(word: Word) {
        word.like = word.like xor true // 状态取反
        viewModel.updateWord(word)
    }

    fun onSetClick(word: Word) {
        val intent = Intent(this, WordDialogActivity::class.java)
        intent.putExtra("id", word.id)
        intent.putExtra("word", word.word)
        intent.putExtra("like_or_not", word.like)
        intent.putExtra("translate", word.translate)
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

    override fun onPause() {
        super.onPause()
        viewModel.saveWords(WordViewModel.PAUSE)
    }

    override fun onStop() {
        super.onStop()
        viewModel.saveWords(WordViewModel.STOP)
        viewModel.savePrimaryKey()
    }

    /*override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
        caller: ComponentCaller
    ) {
        super.onActivityResult(requestCode, resultCode, data, caller)
        when(requestCode) {
            1 -> if(resultCode == RESULT_OK && data != null) { //修改
                val word = data.getStringExtra("word")
                val translate = data.getStringExtra("translate")
                val like = data.getBooleanExtra("like", false)
                val id = data.getLongExtra("id", -1L)
                if(word != null && translate != null && id != -1L) {
                    viewModel.updateWord(Word(word, translate, like), id)
                    recreate()
                }
            }
            2 -> if(resultCode == RESULT_OK && data != null) { //新建
                val word = data.getStringExtra("word")
                val translate = data.getStringExtra("translate")
                val like = data.getBooleanExtra("like", false)
                if(word != null && translate != null) {
                    viewModel.insertWord(Word(word, translate, like))
                    recreate()
                }
            }
        }
    }*/

}